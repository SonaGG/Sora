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

internal class BarrierProgram(private val iterations: Long) {
    private val module = MirModule("barrier")
    private val runtime = RuntimeSymbols(module)
    private val holderLayout = ObjectLayout("Holder", 16, listOf(HOLDER_FIELD))
    private val nodeLayout = ObjectLayout("Node", 16)
    private val tableLayout = ObjectLayout("Table", 16, elementSize = 4, elementsAreReferences = true)
    private val holderType = module.add(holderLayout.typeInfo())
    private val nodeType = module.add(nodeLayout.typeInfo())
    private val tableType = module.add(tableLayout.typeInfo())
    private val setStress = declare("sora_set_stress", MirType.VOID, MirType.I1)
    private val print = declare("sora_print_long", MirType.VOID, MirType.I64)
    private val young = declare("sora_young_collections", MirType.I64)
    private val full = declare("sora_full_collections", MirType.I64)

    fun build(): MirModule {
        val replace = replaceReferences()
        val main = MirFunction("sora_main", MirType.VOID, emptyList(), MANAGED or FunctionFlag.EXPORTED.mask).also(module::add)
        val builder = MirBuilder(main)
        builder.startBlock()
        builder.call(setStress, MirType.VOID, builder.const(MirType.I1, 1))
        builder.call(print, MirType.VOID, builder.call(replace, MirType.I64))
        builder.call(print, MirType.VOID, builder.call(young, MirType.I64))
        builder.call(print, MirType.VOID, builder.call(full, MirType.I64))
        builder.ret()
        return module
    }

    private fun replaceReferences(): Int {
        val function = MirFunction("replace", MirType.I64, emptyList(), MANAGED or FunctionFlag.NO_INLINE.mask)
        val self = module.add(function)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, runtime)
        heap.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val elements = builder.const(MirType.I32, TABLE_ELEMENTS.toLong())
        val table = builder.call(runtime.allocate, MirType.REF, builder.globalAddress(tableType), elements)
        val holder = builder.call(runtime.allocate, MirType.REF, builder.globalAddress(holderType), builder.const(MirType.I32, 0))
        val entry = heap.block
        val loop = builder.nextBlock
        builder.branch(loop)
        heap.startBlock()
        val index = builder.phi(MirType.I64, 2)
        val sum = builder.phi(MirType.I64, 2)
        heap.storeReference(holder, HOLDER_FIELD, createNode(builder, heap, index))
        heap.storeReference(table, TABLE_FIELD, createNode(builder, heap, index))
        createNode(builder, heap, builder.const(MirType.I64, -1))
        val first = readNode(builder, heap.loadReference(holder, HOLDER_FIELD))
        val second = readNode(builder, heap.loadReference(table, TABLE_FIELD))
        val nextSum = builder.binary(MirOp.ADD, sum, builder.binary(MirOp.ADD, first, second))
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

    private fun createNode(builder: MirBuilder, heap: HeapEmitter, value: Int): Int {
        val node = heap.allocate(nodeType, nodeLayout)
        builder.store(builder.offset(node, NODE_FIELD), value, 8)
        return node
    }

    private fun readNode(builder: MirBuilder, node: Int): Int = builder.load(MirType.I64, builder.offset(node, NODE_FIELD), 8)

    private fun declare(name: String, returnType: MirType, vararg parameters: MirType): Int =
        module.add(MirFunction(name, returnType, parameters.asList(), FunctionFlag.NO_SAFEPOINT.mask))

    private companion object {
        val MANAGED = FunctionFlag.MANAGED.mask
        const val HOLDER_FIELD = 8
        const val NODE_FIELD = 8
        const val TABLE_ELEMENTS = 40_000
        const val TABLE_FIELD = 16 + 4 * (TABLE_ELEMENTS - 1)
    }
}
