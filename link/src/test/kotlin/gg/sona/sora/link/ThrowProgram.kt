package gg.sona.sora.link

import gg.sona.sora.lower.HeapEmitter
import gg.sona.sora.lower.ObjectLayout
import gg.sona.sora.lower.RuntimeSymbols
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ThrowProgram(private val iterations: Long, private val depth: Long, private val stress: Boolean) {
    private val module = MirModule("throw")
    private val runtime = RuntimeSymbols(module)
    private val layout = ObjectLayout("Failure", 16)
    private val type = module.add(layout.typeInfo())
    private val print = module.add(MirFunction("sora_print_long", MirType.VOID, listOf(MirType.I64), FunctionFlag.NO_SAFEPOINT.mask))
    private val nanoseconds = module.add(MirFunction("sora_nanoseconds", MirType.I64, emptyList(), FunctionFlag.NO_SAFEPOINT.mask))

    fun build(): MirModule {
        val catcher = catcher(thrower())
        val main = MirFunction("sora_main", MirType.VOID, emptyList(), MANAGED or FunctionFlag.EXPORTED.mask).also(module::add)
        val builder = MirBuilder(main)
        builder.startBlock()
        builder.call(runtime.setStress, MirType.VOID, builder.const(MirType.I1, if (stress) 1 else 0))
        val start = builder.call(nanoseconds, MirType.I64)
        builder.call(print, MirType.VOID, builder.call(catcher, MirType.I64))
        builder.call(print, MirType.VOID, builder.binary(MirOp.SUB, builder.call(nanoseconds, MirType.I64), start))
        builder.ret()
        return module
    }

    private fun thrower(): Int {
        val function = MirFunction("thrower", MirType.I64, listOf(MirType.I64, MirType.I64), MANAGED or FunctionFlag.NO_INLINE.mask)
        val self = module.add(function)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, runtime)
        heap.startBlock()
        val remaining = builder.parameter(0)
        val value = builder.parameter(1)
        val branch = builder.branch(builder.compare(IntPredicate.EQ, remaining, builder.const(MirType.I64, 0)), 1, 1)
        heap.startBlock()
        val failure = node(builder, heap, value)
        builder.call(runtime.throwException, MirType.VOID, failure)
        builder.unreachable()
        val recursion = heap.startBlock()
        builder.retarget(branch, whenTrue = false, recursion)
        val next = builder.binary(MirOp.SUB, remaining, builder.const(MirType.I64, 1))
        val result = builder.call(self, MirType.I64, next, value)
        builder.ret(builder.binary(MirOp.ADD, result, builder.const(MirType.I64, 1)))
        return self
    }

    private fun catcher(thrower: Int): Int {
        val function = MirFunction("catcher", MirType.I64, emptyList(), MANAGED or FunctionFlag.NO_INLINE.mask)
        val self = module.add(function)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, runtime)
        val entry = heap.startBlock()
        val zero = builder.const(MirType.I64, 0)
        builder.branch(1)
        val loop = heap.startBlock()
        val index = builder.phi(MirType.I64, 2)
        val sum = builder.phi(MirType.I64, 2)
        val local = node(builder, heap, index)
        val invoke = builder.invoke(thrower, MirType.I64, builder.const(MirType.I64, depth), index)
        builder.retargetInvoke(invoke, isUnwind = false, heap.startBlock())
        builder.unreachable()
        builder.retargetInvoke(invoke, isUnwind = true, heap.startBlock())
        val caught = heap.exception()
        node(builder, heap, zero)
        val both = builder.binary(MirOp.ADD, read(builder, caught), read(builder, local))
        val nextSum = builder.binary(MirOp.ADD, sum, both)
        val next = builder.binary(MirOp.ADD, index, builder.const(MirType.I64, 1))
        val end = heap.block
        builder.branch(builder.compare(IntPredicate.EQ, next, builder.const(MirType.I64, iterations)), end + 1, loop)
        heap.startBlock()
        builder.ret(nextSum)
        builder.setIncoming(index, 0, entry, zero)
        builder.setIncoming(index, 1, end, next)
        builder.setIncoming(sum, 0, entry, zero)
        builder.setIncoming(sum, 1, end, nextSum)
        return self
    }

    private fun node(builder: MirBuilder, heap: HeapEmitter, value: Int): Int {
        val node = heap.allocate(type, layout)
        builder.store(builder.offset(node, FIELD), value, 8)
        return node
    }

    private fun read(builder: MirBuilder, node: Int): Int = builder.load(MirType.I64, builder.offset(node, FIELD), 8)

    private companion object {
        val MANAGED = FunctionFlag.MANAGED.mask
        const val FIELD = 8
    }
}
