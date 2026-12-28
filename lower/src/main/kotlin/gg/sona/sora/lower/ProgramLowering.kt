package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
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
    internal val classes = ClassTable(this)
    internal val known by lazy { KnownFunctions(resolver) }
    private val functions = HashMap<Declaration, Int>()
    private val externals = HashMap<String, Int>()
    private val bridges = HashMap<Pair<Declaration, Signature>, Int>()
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
        dispatch.complete()
        classes.complete()
        return module
    }

    internal fun signature(function: Declaration) = Signature(types.ofParameters(function), types.ofReturn(function))

    internal fun string(text: String): Int = strings.getOrPut(text) { classes.string(text) }

    internal fun declare(name: String, signature: Signature, flags: Int): Int =
        module.add(MirFunction(name, signature.result.type, signature.parameters.map { it.type }, flags))

    internal fun function(declaration: Declaration): Int = functions[declaration] ?: run {
        val signature = signature(declaration)
        val external = Annotations.argument(declaration, EXTERNAL_ANNOTATION)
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

    private fun define(declaration: Declaration, signature: Signature, index: Int) {
        val intrinsic = Annotations.argument(declaration, INTRINSIC_ANNOTATION)
        val hasBody = declaration[Slot.BODY] != IrTree.NONE
        if (!hasBody && intrinsic == null) throw UnsupportedFeatureException("External function ${declaration.name}")
        if (declaration.source.hasInitializers) {
            throw UnsupportedFeatureException("Top-level property initialization, needed by ${declaration.name},")
        }
        pending.addLast {
            val lowering = FunctionLowering(this, declaration.source, module.functions[index], signature.result)
            if (hasBody) lowering.lowerBody(declaration, signature) else lowering.lowerIntrinsic(checkNotNull(intrinsic), signature)
        }
    }

    internal companion object {
        const val EXTERNAL_ANNOTATION = "kotlin.native.internal/GCUnsafeCall"
        const val INTRINSIC_ANNOTATION = "kotlin.native.internal/TypedIntrinsic"
        private val MANAGED = FunctionFlag.MANAGED.mask
    }
}
