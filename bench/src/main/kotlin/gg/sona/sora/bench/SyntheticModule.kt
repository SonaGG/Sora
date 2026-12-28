package gg.sona.sora.bench

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal object SyntheticModule {
    fun create(functionCount: Int): MirModule {
        val module = MirModule("synthetic")
        val allocate = module.add(MirFunction("allocate", MirType.REF, listOf(MirType.I32), 0))
        val flags = FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask
        val signature = listOf(MirType.REF, MirType.I32)
        repeat(functionCount) { index ->
            val function = MirFunction("function$index", MirType.I64, signature, flags)
            val self = module.add(function)
            fill(MirBuilder(function), allocate, if (index == 0) self else self - 1, index)
        }
        return module
    }

    private fun fill(builder: MirBuilder, allocate: Int, callee: Int, seed: Int) {
        val receiver = builder.parameter(0)
        builder.startBlock()
        val zero = builder.const(MirType.I32, 0)
        val one = builder.const(MirType.I32, 1)
        val initial = builder.const(MirType.I64, seed.toLong())
        builder.branch(1)
        builder.startBlock()
        val index = builder.phi(MirType.I32, 2)
        val sum = builder.phi(MirType.I64, 2)
        builder.branch(builder.compare(IntPredicate.SLT, index, builder.parameter(1)), 2, 5)
        builder.startBlock()
        val item = builder.decode(builder.load(MirType.NARROW, builder.index(builder.offset(receiver, 16), index, 4), 4))
        val value = builder.load(MirType.I64, builder.offset(item, 8), 8)
        val masked = builder.binary(MirOp.AND, value, builder.const(MirType.I64, (seed % 7 + 1).toLong()))
        builder.branch(builder.compare(IntPredicate.EQ, masked, builder.const(MirType.I64, 0)), 3, 4)
        builder.startBlock()
        val created = builder.call(allocate, MirType.REF, builder.const(MirType.I32, seed.toLong()))
        builder.store(builder.offset(created, 8), sum, 8)
        val nested = builder.call(callee, MirType.I64, created, zero)
        builder.branch(4)
        builder.startBlock()
        val addend = builder.phi(MirType.I64, 2)
        val nextSum = builder.binary(MirOp.ADD, sum, addend)
        val nextIndex = builder.binary(MirOp.ADD, index, one)
        builder.branch(1)
        builder.startBlock()
        builder.ret(sum)
        builder.setIncoming(index, 0, 0, zero)
        builder.setIncoming(index, 1, 4, nextIndex)
        builder.setIncoming(sum, 0, 0, initial)
        builder.setIncoming(sum, 1, 4, nextSum)
        builder.setIncoming(addend, 0, 2, value)
        builder.setIncoming(addend, 1, 3, nested)
    }
}
