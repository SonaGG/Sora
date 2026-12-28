package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirType

class ProgramLowering(private val libraries: List<Library>, private val collectsAlways: Boolean = false) {
    internal val module = MirModule("program")
    internal val runtime = RuntimeSymbols(module)
    internal val resolver = Resolver(libraries)
    internal val types = TypeMapper(resolver)
    internal val dispatch = Dispatch(this)
    internal val shapes = ShapeTable(resolver, types)
    internal val classes = ClassTable(this)
    internal val typeTests = TypeTests(this)
    internal val statics = Statics(this)
    internal val storages = StaticStorages(this)
    internal val known by lazy { KnownFunctions(resolver) }
    private val functions = HashMap<Declaration, Int>()
    private val externals = HashMap<String, Int>()
    private val bridges = HashMap<Pair<Declaration, Signature>, Int>()
    private val defaults = HashMap<Pair<Declaration, List<Boolean>>, Int>()
    private val strings = HashMap<String, Int>()
    private val pending = ArrayDeque<() -> Unit>()

    fun lower(entry: String): MirModule {
        classes.string
        val main = EntryPoint(libraries).find(entry)
        val signature = signature(main)
        val start = module.add(MirFunction("sora_main", Representation.UNIT.type, emptyList(), MANAGED or FunctionFlag.EXPORTED.mask))
        val builder = MirBuilder(module.functions[start])
        builder.startBlock()
        if (collectsAlways) builder.call(runtime.setStress, MirType.VOID, builder.const(MirType.I1, 1))
        builder.call(function(main), signature.result.type)
        builder.ret()
        while (pending.isNotEmpty()) pending.removeFirst()()
        classes.number()
        dispatch.complete()
        typeTests.complete()
        statics.complete()
        classes.complete()
        return module
    }

    internal fun signature(function: Declaration): Signature {
        val parameters = types.ofParameters(function)
        if (function.kind == NodeKind.CONSTRUCTOR) return Signature(listOf(Representation.REFERENCE) + parameters, Representation.UNIT)
        return Signature(parameters, types.ofReturn(function))
    }

    internal fun string(text: String): Int = strings.getOrPut(text) { classes.string(text) }

    internal fun declare(name: String, signature: Signature, flags: Int): Int =
        module.add(MirFunction(name, signature.result.type, signature.parameters.map { it.type }, flags))

    internal fun function(declaration: Declaration): Int = functions[declaration] ?: run {
        val signature = signature(declaration)
        val external = if (declaration.name == ANY_TO_STRING) DEFAULT_TO_STRING else Annotations.argument(declaration, EXTERNAL_ANNOTATION)
        if (external == DEFAULT_TO_STRING) classes.needsNames = true
        val index = when {
            declaration.function.isSuspend -> throw UnsupportedFeatureException("Suspending function ${declaration.name}")
            external != null -> externals.getOrPut(external) { declare(external, signature, 0) }
            else -> declare(declaration.name, signature, MANAGED).also { define(declaration, signature, it) }
        }
        functions[declaration] = index
        index
    }

    internal fun bridge(target: Declaration, signature: Signature): Int {
        val actual = signature(target)
        if (actual == signature) return function(target)
        return bridges.getOrPut(target to signature) {
            val index = declare("bridge:${target.name}", signature, MANAGED)
            val callee = function(target)
            val lowering = FunctionLowering(this, target.source, module.functions[index], signature.result)
            lowering.lowerBridge(callee, signature, actual)
            index
        }
    }

    internal fun defaults(target: Declaration, isMissing: BooleanArray, signature: Signature): Int =
        defaults.getOrPut(target to isMissing.toList()) {
            val index = declare("defaults:${target.name}", signature, MANAGED)
            pending.addLast {
                FunctionLowering(this, target.source, module.functions[index], signature.result).lowerDefaults(target, isMissing)
            }
            index
        }

    internal fun initializer(name: String, source: SourceFile, body: FunctionLowering.(Int) -> Unit): LazyInitializer {
        val flag = statics.flag(name)
        val flags = MANAGED or FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask
        val index = declare("initialize:$name", Signature(emptyList(), Representation.UNIT), flags)
        pending.addLast { FunctionLowering(this, source, module.functions[index], Representation.UNIT).body(flag) }
        return LazyInitializer(flag, index)
    }

    private fun define(declaration: Declaration, signature: Signature, index: Int) {
        val intrinsic = Annotations.argument(declaration, INTRINSIC_ANNOTATION)
        val hasBody = declaration[Slot.BODY] != IrTree.NONE
        if (!hasBody && intrinsic == null) throw UnsupportedFeatureException("External function ${declaration.name}")
        pending.addLast {
            val lowering = FunctionLowering(this, declaration.source, module.functions[index], signature.result)
            if (hasBody) lowering.lowerBody(declaration, signature) else lowering.lowerIntrinsic(checkNotNull(intrinsic), signature)
        }
    }

    internal companion object {
        private const val ANY_TO_STRING = "kotlin/Any.toString"
        private const val DEFAULT_TO_STRING = "sora_object_to_string"
        const val EXTERNAL_ANNOTATION = "kotlin.native.internal/GCUnsafeCall"
        const val INTRINSIC_ANNOTATION = "kotlin.native.internal/TypedIntrinsic"
        private val MANAGED = FunctionFlag.MANAGED.mask
    }
}
