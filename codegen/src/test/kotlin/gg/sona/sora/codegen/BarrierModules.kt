package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal object BarrierModules {
    fun rareEscape(): MirModule = module { create, remember, builder ->
        builder.startBlock()
        val instance = create(builder, create)
        builder.store(builder.offset(instance, 8), builder.parameter(1), 8)
        builder.branch(isZero(builder), 1, 4)
        builder.startBlock()
        openBarrier(builder, remember, 2)
        store(builder, instance)
        builder.branch(4)
        builder.startBlock()
        builder.ret(builder.load(MirType.I64, builder.offset(instance, 8), 8))
    }

    fun storeAfterBranches(): MirModule = module { create, remember, builder ->
        builder.startBlock()
        builder.branch(isZero(builder), 1, 4)
        builder.startBlock()
        val first = create(builder, create)
        builder.store(builder.parameter(0), builder.const(MirType.I64, 1), 8)
        openBarrier(builder, remember, 2)
        builder.branch(7)
        builder.startBlock()
        val second = create(builder, create)
        builder.store(builder.offset(builder.parameter(0), 8), builder.const(MirType.I64, 2), 8)
        openBarrier(builder, remember, 5)
        builder.branch(7)
        builder.startBlock()
        val instance = builder.phi(MirType.REF, 2)
        store(builder, instance)
        builder.ret(builder.parameter(1))
        builder.setIncoming(instance, 0, 3, first)
        builder.setIncoming(instance, 1, 6, second)
    }

    private fun create(builder: MirBuilder, create: Int): Int =
        builder.call(create, MirType.REF, builder.parameter(0), builder.const(MirType.I64, 16))

    private fun isZero(builder: MirBuilder): Int = builder.compare(IntPredicate.EQ, builder.parameter(1), builder.const(MirType.I64, 0))

    private fun store(builder: MirBuilder, instance: Int) = builder.store(builder.offset(builder.parameter(2), 8), builder.encode(instance), 4)

    private fun openBarrier(builder: MirBuilder, remember: Int, block: Int) {
        val state = builder.load(MirType.I32, builder.offset(builder.parameter(2), 4), 4, MemoryFlag.RELAXED.mask)
        val unlogged = builder.binary(MirOp.AND, state, builder.const(MirType.I32, 2))
        builder.branch(builder.compare(IntPredicate.EQ, unlogged, builder.const(MirType.I32, 0)), block + 1, block)
        builder.startBlock()
        builder.call(remember, MirType.VOID, builder.parameter(2))
        builder.branch(block + 1)
        builder.startBlock()
    }

    private fun module(build: (Int, Int, MirBuilder) -> Unit): MirModule {
        val module = MirModule("barriers")
        val create = module.add(MirFunction("sora.new", MirType.REF, listOf(MirType.PTR, MirType.I64), 0))
        val remember = module.add(MirFunction("sora_remember", MirType.VOID, listOf(MirType.REF), FunctionFlag.NO_SAFEPOINT.mask))
        val parameters = listOf(MirType.PTR, MirType.I64, MirType.REF)
        val run = MirFunction("run", MirType.I64, parameters, FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(run)
        build(create, remember, MirBuilder(run))
        return module
    }
}
