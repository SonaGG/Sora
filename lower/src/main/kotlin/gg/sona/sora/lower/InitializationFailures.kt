package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class InitializationFailures(private val program: ProgramLowering) {
    private val thrower by lazy {
        val description = "ThrowFileFailedToInitializeException(kotlin.Throwable?){}"
        program.function(program.resolver.topLevelFunction("kotlin.native.internal", description))
    }

    val enter: Int by lazy {
        val function = declare("enterInitializer", 0)
        val builder = MirBuilder(program.module.functions[function])
        builder.startBlock()
        val failed = builder.load(MirType.I8, builder.offset(builder.parameter(0), FAILED_OFFSET), 1)
        builder.branch(builder.compare(IntPredicate.EQ, failed, builder.const(MirType.I8, 0)), 1, 2)
        builder.startBlock()
        builder.store(builder.parameter(0), builder.const(MirType.I8, 1), 1)
        builder.ret()
        builder.startBlock()
        builder.call(thrower, MirType.VOID, builder.nullRef())
        builder.unreachable()
        function
    }

    val fail: Int by lazy {
        val function = declare("failInitializer", FunctionFlag.NO_RETURN.mask)
        val builder = MirBuilder(program.module.functions[function])
        builder.startBlock()
        builder.store(builder.parameter(0), builder.const(MirType.I8, 0), 1)
        builder.store(builder.offset(builder.parameter(0), FAILED_OFFSET), builder.const(MirType.I8, 1), 1)
        builder.call(thrower, MirType.VOID, HeapEmitter(builder, program.runtime).exception())
        builder.unreachable()
        function
    }

    private fun declare(name: String, flags: Int): Int {
        val coldness = FunctionFlag.MANAGED.mask or FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask
        return program.module.add(MirFunction(name, MirType.VOID, listOf(MirType.PTR), coldness or flags))
    }

    companion object {
        const val FLAG_SIZE = 2
        private const val FAILED_OFFSET = 1
    }
}
