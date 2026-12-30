package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class InitializationStates(private val program: ProgramLowering) {
    private val namesTypes: Boolean by lazy { program.module.functions[thrower].parameterTypes.size > 1 }

    private val thrower: Int by lazy {
        val declaration = program.resolver.topLevelFunctionOrNull(PACKAGE, "StaticInitializationFailure(kotlin.Throwable?;kotlin.native.internal.NativePtr){}")
        program.function(declaration ?: program.resolver.topLevelFunction(PACKAGE, "ThrowFileFailedToInitializeException(kotlin.Throwable?){}"))
    }

    val enter: Int by lazy {
        val function = declare("enterInitializer", MirType.I1, 0, listOf(MirType.PTR, MirType.PTR))
        val builder = MirBuilder(program.module.functions[function])
        builder.startBlock()
        val state = builder.call(program.runtime.beginInitialization, MirType.I32, builder.parameter(0))
        builder.branch(builder.compare(IntPredicate.EQ, state, builder.const(MirType.I32, FAILED)), 1, 2)
        builder.startBlock()
        builder.call(reject, MirType.VOID, builder.parameter(1))
        builder.unreachable()
        builder.startBlock()
        builder.ret(builder.compare(IntPredicate.EQ, state, builder.const(MirType.I32, PENDING)))
        function
    }

    val reject: Int by lazy {
        val function = declare("rejectInitializer", MirType.VOID, FunctionFlag.NO_RETURN.mask)
        val builder = MirBuilder(program.module.functions[function])
        builder.startBlock()
        raise(builder, builder.nullRef(), builder.parameter(0))
        function
    }

    val failThread: Int by lazy {
        val function = declare("failThreadInitializer", MirType.VOID, FunctionFlag.NO_RETURN.mask, listOf(MirType.I32))
        val builder = MirBuilder(program.module.functions[function])
        val setter = program.external(ThreadStorageLowering.SET, ThreadStorageLowering.SETTER)
        builder.startBlock()
        val exception = HeapEmitter(builder, program.runtime).exception()
        val index = builder.parameter(0)
        builder.call(setter, MirType.VOID, index, builder.nullRef())
        builder.call(setter, MirType.VOID, builder.binary(MirOp.ADD, index, builder.const(MirType.I32, 1)), exception)
        raise(builder, exception, builder.nullRef(MirType.PTR))
        function
    }

    val fail: Int by lazy {
        val function = declare("failInitializer", MirType.VOID, FunctionFlag.NO_RETURN.mask)
        val builder = MirBuilder(program.module.functions[function])
        builder.startBlock()
        val exception = HeapEmitter(builder, program.runtime).exception()
        end(builder, builder.parameter(0), FAILED)
        raise(builder, exception, builder.nullRef(MirType.PTR))
        function
    }

    fun complete(builder: MirBuilder, flag: Int) = end(builder, builder.globalAddress(flag), DONE)

    fun invalidate(builder: MirBuilder, flag: Int) = end(builder, builder.globalAddress(flag), FAILED)

    fun typeOf(builder: MirBuilder, owner: Declaration?): Int {
        val type = if (owner?.classFlags?.kind == ClassKind.COMPANION_OBJECT) owner.owner else owner
        return if (type == null || !namesTypes) builder.nullRef(MirType.PTR) else builder.globalAddress(program.classes.descriptor(type))
    }

    private fun raise(builder: MirBuilder, reason: Int, type: Int) {
        if (namesTypes) builder.call(thrower, MirType.VOID, reason, type) else builder.call(thrower, MirType.VOID, reason)
        builder.unreachable()
    }

    private fun end(builder: MirBuilder, flag: Int, state: Long) {
        builder.call(program.runtime.endInitialization, MirType.VOID, flag, builder.const(MirType.I32, state))
    }

    private fun declare(name: String, result: MirType, flags: Int, parameters: List<MirType> = listOf(MirType.PTR)): Int {
        val coldness = FunctionFlag.MANAGED.mask or FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask
        return program.module.add(MirFunction(name, result, parameters, coldness or flags))
    }

    private companion object {
        const val PACKAGE = "kotlin.native.internal"
        const val PENDING = 0L
        const val DONE = 1L
        const val FAILED = 2L
    }
}
