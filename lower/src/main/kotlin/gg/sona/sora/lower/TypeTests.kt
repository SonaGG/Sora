package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class TypeTests(private val program: ProgramLowering) {
    private val tests = LinkedHashMap<Declaration, Int>()

    fun test(type: Declaration): Int = tests.getOrPut(type) {
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.ALWAYS_INLINE.mask
        program.declare("is:${type.uniqueName}", Signature(listOf(Representation.REFERENCE), Representation.BOOLEAN), flags)
    }

    fun complete() {
        for ((type, function) in tests) {
            val matches = program.classes.instantiated.filter { it.supertypes.any { supertype -> program.resolver.isSubclass(supertype, type) } }
            val builder = MirBuilder(program.module.functions[function])
            builder.startBlock()
            builder.ret(emit(builder, type, matches))
        }
    }

    private fun emit(builder: MirBuilder, type: Declaration, matches: List<ClassInfo>): Int {
        if (matches.isEmpty()) return builder.const(MirType.I1, 0)
        if (type.name == ANY) return builder.const(MirType.I1, 1)
        val actual = builder.toPointer(builder.load(MirType.I32, builder.parameter(0), Int.SIZE_BYTES, AliasGroup.mask(AliasGroup.TYPE)))
        if (matches.size == 1) return builder.compare(IntPredicate.EQ, actual, builder.globalAddress(matches.single().typeInfo))
        val id = builder.load(MirType.I32, actual, Int.SIZE_BYTES, MemoryFlag.INVARIANT.mask)
        val ranges = ranges(matches.map { it.id }.sorted())
        if (ranges.size > MAXIMUM_RANGES) return lookUp(builder, id, type, matches)
        return ranges.map { contains(builder, id, it) }.reduce { left, right -> builder.binary(MirOp.OR, left, right) }
    }

    private fun contains(builder: MirBuilder, id: Int, range: IntRange): Int {
        val distance = builder.binary(MirOp.SUB, id, builder.const(MirType.I32, range.first.toLong()))
        return builder.compare(IntPredicate.ULE, distance, builder.const(MirType.I32, (range.last - range.first).toLong()))
    }

    private fun lookUp(builder: MirBuilder, id: Int, type: Declaration, matches: List<ClassInfo>): Int {
        val words = IntArray(program.classes.instantiated.size / Int.SIZE_BITS + 1)
        for (match in matches) words[match.id / Int.SIZE_BITS] = words[match.id / Int.SIZE_BITS] or (1 shl match.id % Int.SIZE_BITS)
        val bytes = ByteBuffer.allocate(words.size * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        words.forEach(bytes::putInt)
        val table = program.module.add(MirGlobal("subclasses:${type.name}", bytes.array(), Int.SIZE_BYTES, isConstant = true, isExported = false))
        val position = builder.binary(MirOp.LSHR, id, builder.const(MirType.I32, 5))
        val address = builder.index(builder.globalAddress(table), builder.convert(MirOp.ZEXT, position, MirType.I64), Int.SIZE_BYTES)
        val word = builder.load(MirType.I32, address, Int.SIZE_BYTES)
        val shifted = builder.binary(MirOp.LSHR, word, builder.binary(MirOp.AND, id, builder.const(MirType.I32, 31)))
        return builder.convert(MirOp.TRUNC, shifted, MirType.I1)
    }

    private fun ranges(ids: List<Int>): List<IntRange> = buildList {
        for (id in ids) {
            val last = lastOrNull()
            if (last != null && last.last == id - 1) this[lastIndex] = last.first..id else add(id..id)
        }
    }

    private companion object {
        const val MAXIMUM_RANGES = 2
        const val ANY = "kotlin/Any"
    }
}
