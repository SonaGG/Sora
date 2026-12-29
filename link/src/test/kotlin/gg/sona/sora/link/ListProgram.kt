package gg.sona.sora.link

import gg.sona.sora.lower.ObjectLayout
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ListProgram(private val nodes: Long, private val stress: Boolean) {
    private val module = MirModule("list")
    private val nodeType = module.add(ObjectLayout("Node", 24, listOf(16)).typeInfo())
    private val allocate = declare("sora_allocate", MirType.REF, MirType.PTR, MirType.I32)
    private val setStress = declare("sora_set_stress", MirType.VOID, MirType.I1)
    private val collections = declare("sora_young_collections", MirType.I64)
    private val print = declare("sora_print_long", MirType.VOID, MirType.I64)

    fun build(): MirModule {
        val build = buildList()
        val sum = sumList()
        val managed = FunctionFlag.MANAGED.mask or FunctionFlag.EXPORTED.mask
        val main = MirFunction("sora_main", MirType.VOID, emptyList(), managed).also(module::add)
        val builder = MirBuilder(main)
        builder.startBlock()
        builder.call(setStress, MirType.VOID, builder.const(MirType.I1, if (stress) 1 else 0))
        val list = builder.call(build, MirType.REF, builder.const(MirType.I64, nodes))
        val other = builder.call(build, MirType.REF, builder.const(MirType.I64, nodes / 2))
        builder.call(print, MirType.VOID, builder.call(sum, MirType.I64, list))
        builder.call(print, MirType.VOID, builder.call(sum, MirType.I64, other))
        builder.call(print, MirType.VOID, builder.call(collections, MirType.I64))
        builder.ret()
        return module
    }

    private fun buildList(): Int {
        val function = MirFunction("build", MirType.REF, listOf(MirType.I64), FLAGS)
        val index = module.add(function)
        val builder = MirBuilder(function)
        builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val count = builder.const(MirType.I32, 0)
        val type = builder.globalAddress(nodeType)
        val empty = builder.nullRef()
        builder.branch(1)
        builder.startBlock()
        val position = builder.phi(MirType.I64, 2)
        val head = builder.phi(MirType.REF, 2)
        val garbage = builder.call(allocate, MirType.REF, type, count)
        builder.store(builder.offset(garbage, 8), builder.const(MirType.I64, -1), 8)
        val node = builder.call(allocate, MirType.REF, type, count)
        builder.store(builder.offset(node, 8), position, 8)
        builder.store(builder.offset(node, 16), builder.encode(head), 4)
        val next = builder.binary(MirOp.ADD, position, builder.const(MirType.I64, 1))
        builder.branch(builder.compare(IntPredicate.EQ, next, builder.parameter(0)), 2, 1)
        builder.startBlock()
        builder.ret(node)
        builder.setIncoming(position, 0, 0, zero)
        builder.setIncoming(position, 1, 1, next)
        builder.setIncoming(head, 0, 0, empty)
        builder.setIncoming(head, 1, 1, node)
        return index
    }

    private fun sumList(): Int {
        val function = MirFunction("sum", MirType.I64, listOf(MirType.REF), FLAGS)
        val index = module.add(function)
        val builder = MirBuilder(function)
        builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val empty = builder.nullRef()
        builder.branch(1)
        builder.startBlock()
        val current = builder.phi(MirType.REF, 2)
        val total = builder.phi(MirType.I64, 2)
        val updated = builder.binary(MirOp.ADD, total, builder.load(MirType.I64, builder.offset(current, 8), 8))
        val next = builder.decode(builder.load(MirType.NARROW, builder.offset(current, 16), 4))
        builder.branch(builder.compare(IntPredicate.EQ, next, empty), 2, 1)
        builder.startBlock()
        builder.ret(updated)
        builder.setIncoming(current, 0, 0, builder.parameter(0))
        builder.setIncoming(current, 1, 1, next)
        builder.setIncoming(total, 0, 0, zero)
        builder.setIncoming(total, 1, 1, updated)
        return index
    }

    private fun declare(name: String, returnType: MirType, vararg parameters: MirType): Int =
        module.add(MirFunction(name, returnType, parameters.asList(), 0))

    private companion object {
        val FLAGS = FunctionFlag.MANAGED.mask or FunctionFlag.NO_INLINE.mask
    }
}
