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
    private val tests = LinkedHashMap<Any, TypeTest>()

    fun test(type: Declaration): Int = program.objective.test(type) ?: test(type, type.uniqueName, type.name == ANY) { program.dispatch.inheriting(type) }

    fun test(closure: Closure): Int {
        val identity = checkNotNull(closure.identity)
        return test(identity, closure.shape.layout.name, matchesAll = false) { program.classes.instantiated.filter { it.closure?.identity == identity } }
    }

    private fun test(key: Any, name: String, matchesAll: Boolean, matches: () -> List<ClassInfo>): Int = tests.getOrPut(key) {
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.ALWAYS_INLINE.mask
        val signature = Signature(listOf(Representation.REFERENCE), Representation.BOOLEAN)
        val function = program.declare("is:$name", signature, flags)
        if (key is Declaration) program.identify(function, key.identity, key.source.unit)
        TypeTest(function, name, matchesAll, matches)
    }.function

    fun numbered(): Set<ClassInfo> = tests.values.filter(TypeTest::needsNumbers).flatMapTo(HashSet(), TypeTest::matches)

    fun matches(): Map<Int, Set<Int>> = tests.values.associate { test -> test.function to test.matches.mapTo(HashSet()) { it.typeInfo } }

    fun complete() {
        for (test in tests.values) {
            val builder = MirBuilder(program.module.functions[test.function])
            builder.startBlock()
            builder.ret(emit(builder, test))
        }
    }

    private fun emit(builder: MirBuilder, test: TypeTest): Int {
        val matches = test.matches
        if (matches.isEmpty()) return builder.const(MirType.I1, 0)
        if (test.matchesAll) return builder.const(MirType.I1, 1)
        val actual = builder.toPointer(builder.load(MirType.I32, builder.parameter(0), Int.SIZE_BYTES, AliasGroup.mask(AliasGroup.TYPE)))
        if (matches.size == 1) return builder.compare(IntPredicate.EQ, actual, builder.globalAddress(matches.single().typeInfo))
        val id = builder.load(MirType.I32, actual, Int.SIZE_BYTES, MemoryFlag.INVARIANT.mask)
        val ranges = IdRanges.of(matches.map { it.id }.sorted())
        if (ranges.size > MAXIMUM_RANGES) return lookUp(builder, id, test.name, matches)
        return ranges.map { contains(builder, id, it) }.reduce { left, right -> builder.binary(MirOp.OR, left, right) }
    }

    private fun contains(builder: MirBuilder, id: Int, range: IntRange): Int {
        val distance = builder.binary(MirOp.SUB, id, builder.const(MirType.I32, range.first.toLong()))
        return builder.compare(IntPredicate.ULE, distance, builder.const(MirType.I32, (range.last - range.first).toLong()))
    }

    private fun lookUp(builder: MirBuilder, id: Int, name: String, matches: List<ClassInfo>): Int {
        val words = IntArray((program.classes.highestId / Int.SIZE_BITS).takeHighestOneBit() * 2 + 1)
        for (match in matches) words[match.id / Int.SIZE_BITS] = words[match.id / Int.SIZE_BITS] or (1 shl match.id % Int.SIZE_BITS)
        val bytes = ByteBuffer.allocate(words.size * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        words.forEach(bytes::putInt)
        val table = program.module.add(MirGlobal("subclasses:$name", bytes.array(), Int.SIZE_BYTES, isConstant = true, isExported = false))
        val position = builder.binary(MirOp.LSHR, id, builder.const(MirType.I32, 5))
        val address = builder.index(builder.globalAddress(table), builder.convert(MirOp.ZEXT, position, MirType.I64), Int.SIZE_BYTES)
        val word = builder.load(MirType.I32, address, Int.SIZE_BYTES)
        val shifted = builder.binary(MirOp.LSHR, word, builder.binary(MirOp.AND, id, builder.const(MirType.I32, 31)))
        return builder.convert(MirOp.TRUNC, shifted, MirType.I1)
    }

    private companion object {
        const val MAXIMUM_RANGES = 2
        const val ANY = "kotlin/Any"
    }
}
