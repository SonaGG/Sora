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

internal class TreesProgram(private val iterations: Long) {
    private val module = MirModule("trees")
    private val runtime = RuntimeSymbols(module)
    private val layout = ObjectLayout("Tree", 16, listOf(8, 12))
    private val treeType = module.add(layout.typeInfo())
    private val print = declare("sora_print_long", MirType.VOID, MirType.I64)
    private val clock = declare("sora_nanoseconds", MirType.I64)
    private val full = declare("sora_full_collections", MirType.I64)
    private val create = createTree()
    private val count = countTree()

    fun build(): MirModule {
        val program = program()
        val main = MirFunction("sora_main", MirType.VOID, emptyList(), MANAGED or FunctionFlag.EXPORTED.mask).also(module::add)
        val builder = MirBuilder(main)
        builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        builder.branch(1)
        builder.startBlock()
        val index = builder.phi(MirType.I64, 2)
        val start = builder.call(clock, MirType.I64)
        val checksum = builder.call(program, MirType.I64)
        builder.call(print, MirType.VOID, builder.binary(MirOp.SUB, builder.call(clock, MirType.I64), start))
        builder.call(print, MirType.VOID, checksum)
        val next = builder.binary(MirOp.ADD, index, builder.const(MirType.I64, 1))
        builder.branch(builder.compare(IntPredicate.EQ, next, builder.const(MirType.I64, iterations)), 2, 1)
        builder.startBlock()
        builder.call(print, MirType.VOID, builder.call(full, MirType.I64))
        builder.ret()
        builder.setIncoming(index, 0, 0, zero)
        builder.setIncoming(index, 1, 1, next)
        return module
    }

    private fun createTree(): Int {
        val function = MirFunction("create", MirType.REF, listOf(MirType.I32), MANAGED)
        val self = module.add(function)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, runtime)
        heap.startBlock()
        val leafCheck = builder.compare(IntPredicate.EQ, builder.parameter(0), builder.const(MirType.I32, 0))
        builder.branch(leafCheck, 1, 5)
        heap.startBlock()
        val leaf = heap.allocate(treeType, layout)
        builder.ret(leaf)
        heap.startBlock()
        val below = builder.binary(MirOp.SUB, builder.parameter(0), builder.const(MirType.I32, 1))
        val left = builder.call(self, MirType.REF, below)
        val right = builder.call(self, MirType.REF, below)
        val tree = heap.allocate(treeType, layout)
        heap.initializeReference(tree, 8, left)
        heap.initializeReference(tree, 12, right)
        builder.ret(tree)
        return self
    }

    private fun countTree(): Int {
        val function = MirFunction("count", MirType.I64, listOf(MirType.REF), MANAGED)
        val self = module.add(function)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, runtime)
        heap.startBlock()
        val zero = builder.const(MirType.I64, 0)
        builder.branch(builder.compare(IntPredicate.EQ, builder.parameter(0), builder.nullRef()), 1, 2)
        heap.startBlock()
        builder.ret(zero)
        heap.startBlock()
        val left = builder.call(self, MirType.I64, heap.loadReference(builder.parameter(0), 8))
        val right = builder.call(self, MirType.I64, heap.loadReference(builder.parameter(0), 12))
        builder.ret(builder.binary(MirOp.ADD, builder.binary(MirOp.ADD, left, right), builder.const(MirType.I64, 1)))
        return self
    }

    private fun program(): Int {
        val function = MirFunction("trees", MirType.I64, emptyList(), MANAGED or FunctionFlag.NO_INLINE.mask)
        val self = module.add(function)
        val builder = MirBuilder(function)
        builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val depth = builder.const(MirType.I32, 14)
        val retained = builder.call(create, MirType.REF, builder.const(MirType.I32, 16))
        builder.branch(1)
        builder.startBlock()
        val index = builder.phi(MirType.I64, 2)
        val sum = builder.phi(MirType.I64, 2)
        val nextSum = builder.binary(MirOp.ADD, sum, builder.call(count, MirType.I64, builder.call(create, MirType.REF, depth)))
        val next = builder.binary(MirOp.ADD, index, builder.const(MirType.I64, 1))
        builder.branch(builder.compare(IntPredicate.EQ, next, builder.const(MirType.I64, 64)), 2, 1)
        builder.startBlock()
        builder.ret(builder.binary(MirOp.ADD, nextSum, builder.call(count, MirType.I64, retained)))
        builder.setIncoming(index, 0, 0, zero)
        builder.setIncoming(index, 1, 1, next)
        builder.setIncoming(sum, 0, 0, zero)
        builder.setIncoming(sum, 1, 1, nextSum)
        return self
    }

    private fun declare(name: String, returnType: MirType, vararg parameters: MirType): Int =
        module.add(MirFunction(name, returnType, parameters.asList(), FunctionFlag.NO_SAFEPOINT.mask))

    private companion object {
        val MANAGED = FunctionFlag.MANAGED.mask
    }
}
