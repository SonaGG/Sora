package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.manual.ManualFunctions
import gg.sona.sora.lower.manual.ManualStorage
import gg.sona.sora.lower.manual.PassedBoxes
import gg.sona.sora.lower.ownership.ir.ClosingPlan
import gg.sona.sora.lower.ownership.ir.OwnershipCheck
import gg.sona.sora.lower.survey.AllocationSurvey
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule

class ProgramLowering(
    private val libraries: List<Library>,
    private val collectsAlways: Boolean = false,
    internal val checksCasts: Boolean = false,
    internal val checksAssertions: Boolean = false,
    internal val abi: ForeignAbi = ForeignAbi.WINDOWS_X64,
    private val processorLimit: Int? = null,
    private val usesFieldFacts: Boolean = true,
    internal val delaysFrames: Boolean = false,
    internal val survey: AllocationSurvey? = null,
    internal val collects: Boolean = true,
    internal val parallelism: Parallelism = Parallelism.NONE,
) {
    internal val module = MirModule("program")
    internal val runtime = RuntimeSymbols(module, collects)
    internal val fields = FieldTable()
    internal val scopes = HashMap<Int, FunctionScope>()
    internal val initialized = HashMap<Int, Set<Int>>()
    private val lazyInitializers = ArrayList<LazyInitializer>()
    internal val manualFunctions = ManualFunctions(this)
    internal val passedBoxes = PassedBoxes(this)
    internal val resolver = Resolver(libraries)
    internal val types = TypeMapper(resolver)
    internal val bounds = TypeBounds(resolver, types)
    internal val guards = Guards(this)
    internal val trusted = TrustedTypes(this)
    internal val sharedVariables = SharedVariables(this)
    internal val captures = CaptureTable(types, sharedVariables)
    internal val dispatch = Dispatch(this)
    internal val shapes = ShapeTable(this)
    internal val classes = ClassTable(this)
    internal val coroutines = CoroutineTable(this)
    internal val closures = ClosureTable(this)
    internal val foreignTypes = ForeignTypeTable(this)
    internal val foreignFunctions = ForeignFunctionTable(module)
    internal val objective = ObjectiveTable(this)
    internal val callbacks = CallbackTable(this)
    internal val arrays = ArrayTable(this)
    internal val flat = FlatTable(this)
    internal val boxes = BoxTable(this)
    internal val throwers = Throwers(this)
    internal val typeTests = TypeTests(this)
    internal val arrayList by lazy(LazyThreadSafetyMode.NONE) { ArrayListFields.of(this) }
    internal val statics = Statics(this)
    internal val reflection = TypeReflection(this)
    internal val threadStorages = ThreadStorages(this)
    internal val runtimeCalls = RuntimeCallTable(this)
    internal val initializations = InitializationStates(this)
    internal val associations = AssociatedObjects(this)
    internal val synthetics = SyntheticMembers(this)
    internal val storages = StaticStorages(this)
    private val inlining = InlineRequests(module, isOptimized = !checksCasts)
    internal val known by lazy { KnownFunctions(resolver) }
    private val functions = HashMap<Declaration, Int>()
    private val emissions = Emissions(module, runtime)
    private val externals = ExternalTable(this)
    private val bridges = HashMap<Triple<Int, Signature, List<Guard>>, Int>()
    private val defaults = HashMap<Pair<Declaration, List<Boolean>>, Int>()
    private val strings = HashMap<String, Int>()
    private val pending = ArrayDeque<() -> Unit>()
    internal val tests = TestSuites(this)
    internal val siteReport by lazy { declare("report:sites", Signature(emptyList(), Representation.UNIT), MANAGED or FunctionFlag.NO_INLINE.mask) }

    fun lower(entry: String, tested: List<Library> = emptyList(), exporting: List<Library> = emptyList()): MirModule {
        classes.string
        val ownership = OwnershipCheck(libraries, resolver, checksAll = !collects)
        closings = ownership.run()
        if (!collects) manual = ManualStorage(resolver, ownership.emptying)
        val entries = EntryPoint(libraries, types)
        val main = if (exporting.isEmpty()) entries.find(entry) else null
        if (main == null) exports = LibraryExports(this, exporting).declare()
        val initializers = tests.initializers(tested)
        val signature = Signature(emptyList(), Representation.UNIT)
        val start = declare("sora_main", signature, MANAGED or FunctionFlag.EXPORTED.mask)
        main?.let(::function)
        drain()
        val eager = entries.eagerSources().map(storages::eagerInitializer)
        val fill = declare("fill:boxes", signature, MANAGED)
        lowering((main ?: known.describeThrowable).scope, start, signature.result).thunks.main(main, initializers, collectsAlways, processorLimit, listOf(fill) + eager, if (survey == null) null else siteReport)
        drain()
        boxes.fill(fill)
        dispatch.complete()
        associations.complete()
        classes.number(typeTests.numbered())
        typeTests.complete()
        if (!checksCasts && usesFieldFacts) StaticInitialization(this, lazyInitializers.filterNot { it.isRevocable }).run()
        statics.complete()
        threadStorages.complete()
        classes.complete()
        inlining.refuseRecursion(dispatch.all)
        if (!checksCasts && usesFieldFacts) specialize()
        survey?.separate(this)
        if (!checksCasts) allocations = ProgramFacts(this, usesFieldFacts).apply(main?.let(::function))
        if (!checksCasts) boxes.fill(fill)
        return module
    }

    private fun specialize() {
        val constructions = Constructions(module, fields, runtime, initialized, dispatch.all)
        constructions.analyze()
        Specialization(this, constructions).run()
        AbandonedFunctions(module, dispatch.all, passedBoxes::isOwned).empty()
        ProgramConstants(this, constructions).run()
    }

    internal var manual: ManualStorage? = null
        private set

    internal var closings = ClosingPlan.NONE
        private set

    var exports = emptyList<ExportedFunction>()
        private set

    var allocations: AllocationReport? = null
        private set

    val warnings: List<String> get() = inlining.warnings + tests.warnings
    val foreignLibraries: Set<Library> get() = foreignFunctions.libraries
    val linkerOptions: List<String> get() = objective.linkerOptions

    internal fun signature(function: Declaration): Signature {
        val parameters = capturesOf(function).map { it.representation } + types.ofParameters(function)
        if (function.kind != NodeKind.CONSTRUCTOR) return suspending(function, Signature(parameters, types.ofReturn(function)))
        val owner = checkNotNull(function.owner)
        if (types.isUnboxed(owner)) return Signature(parameters, types.returned(types.ofValueClass(owner)))
        return Signature(listOf(Representation.REFERENCE) + parameters, Representation.UNIT)
    }

    internal fun suspending(function: Declaration, signature: Signature): Signature =
        if (function.isSuspend) Signature(signature.parameters + Representation.REFERENCE, Representation.REFERENCE) else signature

    internal fun capturesOf(function: Declaration): List<Capture> = captures.ofCallable(function)

    internal fun isLowered(name: String): Boolean = functions.keys.any { it.name == name }

    internal fun string(text: String): Int = strings.getOrPut(text) { classes.string(text) }

    internal fun declare(name: String, signature: Signature, flags: Int): Int = emissions.declare(name, signature, flags)

    internal fun function(declaration: Declaration): Int = functions[declaration] ?: run {
        val signature = signature(declaration)
        val external = NativeBodies.of(declaration) ?: Annotations.argument(declaration, EXTERNAL_ANNOTATION)
        if (external in NEED_NAMES) classes.needsNames = true
        if (external == TYPE_TEST) classes.needsInstances = true
        if (external == COLLECTION_RECORD) runtimeCalls.exportMembers(checkNotNull(declaration.owner))
        val index = when {
            external == AssociatedObjects.EXTERNAL -> associations.finder(signature)
            external != null && !ExternalLowering.isInline(external) -> external(external, signature).also { objective.use(external, isDeclared = true) }
            else -> declare(declaration.name, signature, MANAGED or inlining.flags(declaration) or AllocationRequests.flags(declaration)).also {
                inlining.add(it)
                module.functions[it].identity = declaration.identity
                define(declaration, signature, it, external)
            }.let { manualFunctions.complete(declaration, signature, it) }
        }
        functions[declaration] = index
        if (declaration.isContainer) scopes[index] = if (declaration.owner?.kind == NodeKind.CLASS) FunctionScope.RECEIVER else FunctionScope.CALL
        index
    }

    internal fun bridge(target: Declaration, signature: Signature, guards: List<Guard> = emptyList()): Int =
        adapt(function(target), signature(target), signature, target, guards)

    internal fun adapt(function: Int, actual: Signature, expected: Signature, origin: Declaration, guards: List<Guard>): Int {
        if (actual == expected && guards.isEmpty()) return function
        return bridges.getOrPut(Triple(function, expected, guards)) {
            val index = declare("bridge:${module.functions[function].name}", expected, MANAGED)
            identify(index, module.functions[function].identity, module.functions[function].origin, guards.size)
            scopes[function]?.let { scopes[index] = it }
            passedBoxes.addBridge(index, expected, actual, isGuarded = guards.isNotEmpty())
            lowering(origin.scope, index, expected.result).thunks.bridge(function, expected, actual, guards)
            index
        }
    }

    internal fun defaults(target: Declaration, isMissing: BooleanArray, signature: Signature): Int =
        defaults.getOrPut(target to isMissing.toList()) {
            lowered("defaults:${target.name}", signature, target.scope, isSuspend = target.isSuspend, isShared = true) { lowerDefaults(target, isMissing) }
                .also { identify(it, target.identity, target.source.unit, isMissing.toList()) }
        }

    internal fun initializer(name: String, scope: Scope, isRevocable: Boolean = false, globals: Set<Int> = emptySet(), body: FunctionLowering.(Int) -> Unit): LazyInitializer {
        val flag = statics.flag(name)
        val flags = MANAGED or FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask
        val index = lowered("initialize:$name", Signature(emptyList(), Representation.UNIT), scope, flags) { body(flag) }
        if (!isRevocable) initialized[index] = globals
        return LazyInitializer(flag, index, isRevocable).also(lazyInitializers::add).also { if (!collects) manualFunctions.keepApart(index) }
    }

    internal fun lowered(
        name: String,
        signature: Signature,
        scope: Scope,
        flags: Int = MANAGED,
        isSuspend: Boolean = false,
        isShared: Boolean = false,
        body: FunctionLowering.() -> Unit,
    ): Int {
        val index = declare(name, signature, flags)
        module.functions[index].identity = scope.identity
        if (!isShared) place(index, scope)
        schedule(index) { if (isSuspend) lowerSuspending(scope, index, signature, body) else lowering(scope, index, signature.result).body() }
        return index
    }

    internal fun lowered(function: MirFunction, scope: Scope, body: FunctionLowering.() -> Unit): Int {
        val index = module.add(function)
        place(index, scope)
        schedule(index) { lowering(scope, index, Representation.UNIT).body() }
        return index
    }

    internal fun identify(function: Int, vararg parts: Any?) = module.functions[function].run { identity = Identity.of(*parts) }

    private fun place(function: Int, scope: Scope) = module.functions[function].run { origin = scope.unit }

    private fun lowerSuspending(scope: Scope, function: Int, signature: Signature, lower: FunctionLowering.() -> Unit) {
        val target = module.functions[function]
        val body = MirFunction(target.name, target.returnType, target.parameterTypes, target.flags)
        body.origin = target.origin
        body.identity = target.identity
        val emission = emissions.begin(function, body)
        emission.completion = body.parameterTypes.lastIndex
        FunctionLowering(LoweringContext(this, scope, emission), signature.result).lower()
        if (emission.suspension == Flow.NONE) target.adopt(body) else coroutines.lower(body, function)
    }

    private fun lowering(scope: Scope, function: Int, result: Representation) =
        FunctionLowering(LoweringContext(this, scope, emissions.begin(function)), result)

    private fun schedule(function: Int, action: () -> Unit) {
        pending.addLast {
            action()
            module.functions[function].trim()
        }
    }

    private fun drain() {
        do {
            while (pending.isNotEmpty()) pending.removeFirst()()
        } while (associations.discover())
    }

    internal fun external(name: String, signature: Signature): Int = externals.of(name, signature)

    internal fun require(name: String) = externals.require(name)

    private fun define(declaration: Declaration, signature: Signature, index: Int, external: String?) {
        place(index, declaration.scope)
        val intrinsic = Annotations.argument(declaration, INTRINSIC_ANNOTATION)
        val hasBody = declaration[Slot.BODY] != IrTree.NONE
        val isForeign = !hasBody && ForeignTypes.isForeign(declaration, resolver)
        if (!hasBody && intrinsic == null && external == null && !isForeign) throw UnsupportedFeatureException("External function ${declaration.name}")
        if (declaration.isSuspend) {
            schedule(index) { lowerSuspending(declaration.scope, index, signature) { lowerBody(declaration, signature) } }
            return
        }
        schedule(index) {
            val lowering = lowering(declaration.scope, index, signature.result)
            when {
                declaration.name == COMMON_FRAMES -> lowering.thunks.commonFrames(declaration)
                declaration.name == THROWABLE_TO_STRING -> lowering.thunks.describe().also { classes.needsNames = true }
                ProgressionLowering.replaces(declaration, signature) -> lowering.lowerReplacement { ProgressionLowering.end(it, signature.result) }
                ListStorage.replaces(declaration) -> lowering.lowerReplacement(ListStorage::growth)
                external != null -> lowering.lowerExternal(external, signature)
                isForeign -> lowering.lowerForeign(declaration, signature)
                hasBody -> lowering.lowerBody(declaration, signature)
                else -> lowering.lowerIntrinsic(checkNotNull(intrinsic), signature)
            }
        }
    }

    internal companion object {
        private const val COMMON_FRAMES = "kotlin/Throwable.ExceptionTraceBuilder.commonStackFrames"
        private const val THROWABLE_TO_STRING = "kotlin/Throwable.toString"
        private const val COLLECTION_RECORD = "Kotlin_Internal_GC_GCInfoBuilder_Fill"
        private const val TYPE_TEST = "Kotlin_TypeInfo_isInstance"
        private val NEED_NAMES = setOf(NativeBodies.DEFAULT_TO_STRING, "Kotlin_TypeInfo_getPackageName", "Kotlin_TypeInfo_getRelativeName")
        const val EXTERNAL_ANNOTATION = "kotlin.native.internal/GCUnsafeCall"
        const val INTRINSIC_ANNOTATION = "kotlin.native.internal/TypedIntrinsic"
        private val MANAGED = FunctionFlag.MANAGED.mask
    }
}
