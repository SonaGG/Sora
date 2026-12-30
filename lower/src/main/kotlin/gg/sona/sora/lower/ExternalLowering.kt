package gg.sona.sora.lower

import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ExternalLowering(
    private val program: ProgramLowering,
    private val builder: MirBuilder,
    private val heap: HeapEmitter,
    private val flow: Flow,
) {
    fun lower(name: String, arguments: IntArray): Int {
        ELEMENT_ADDRESSES[name]?.let { return builder.toPointer(builder.addressBits(elementAddress(it, arguments[0], arguments[1]))) }
        ByteAccess.of(name)?.let { return bytes(it, arguments) }
        if (name in COPIES) return copy(name, arguments)
        val [type, operation] = ARRAY_OPERATIONS[name.removeSuffix(UNCHECKED)] ?: return lowerOther(name, arguments)
        val array = arguments[0]
        if (operation == ArrayOperation.getArrayLength) return heap.arrayLength(array)
        val address = if (name.endsWith(UNCHECKED)) address(type, array, arguments[1]) else elementAddress(type, array, arguments[1])
        if (operation == ArrayOperation.get) return heap.load(address, type.element, AliasGroup.elements(type.element.kind))
        heap.storeElement(array, address, type, arguments[2])
        return Flow.NONE
    }

    fun elementAddress(type: ArrayType, array: Int, index: Int): Int {
        checkIndex(index, heap.arrayLength(array), "ArrayIndexOutOfBoundsException")
        return address(type, array, index)
    }

    private fun address(type: ArrayType, array: Int, index: Int): Int =
        builder.index(builder.offset(array, type.dataOffset, FieldTable.ELEMENTS), index, type.element.size)

    private fun bytes(access: ByteAccess, arguments: IntArray): Int {
        val array = arguments[0]
        val last = builder.binary(MirOp.ADD, widen(arguments[1]), builder.const(MirType.I64, access.element.size - 1L))
        checkIndex(last, widen(heap.arrayLength(array)), "ArrayIndexOutOfBoundsException")
        val address = address(ArrayType.ByteArray, array, arguments[1])
        val flags = AliasGroup.mask(AliasGroup.elements(ArrayType.ByteArray.element.kind))
        if (!access.isStore) return builder.load(access.element.type, address, 1, flags)
        builder.store(address, arguments[2], 1, flags)
        return Flow.NONE
    }

    private fun copy(name: String, arguments: IntArray): Int {
        val [source, from, target, to, count] = arguments
        val copied = flow.join()
        val isEmpty = flow.split(builder.compare(IntPredicate.EQ, count, builder.const(MirType.I32, 0)))
        check(builder.compare(IntPredicate.ULE, from, heap.arrayLength(source)), "ArrayIndexOutOfBoundsException")
        check(builder.compare(IntPredicate.ULE, to, heap.arrayLength(target)), "ArrayIndexOutOfBoundsException")
        flow.jump(copied)
        flow.enterFalse(isEmpty)
        flow.call(program.external(name, COPY), MirType.VOID, *arguments)
        flow.jump(copied)
        return flow.place(copied)
    }

    private fun widen(value: Int): Int = builder.convert(MirOp.ZEXT, value, MirType.I64)

    private fun lowerOther(name: String, arguments: IntArray): Int = when (name) {
        "Kotlin_Double_isNaN", "Kotlin_Float_isNaN" -> builder.compare(FloatPredicate.UNE, arguments[0], arguments[0])
        "Kotlin_String_getStringLength" -> stringLength(arguments[0])
        "Kotlin_String_get" -> character(arguments[0], arguments[1])
        "Kotlin_Any_getTypeInfo" -> heap.typeInfo(arguments[0])
        IDENTITY_HASH -> identityHash(arguments[0])
        "Kotlin_emptyArray" -> builder.objectAddress(program.arrays.empty(ArrayType.Array))
        "Kotlin_Double_toInt", "Kotlin_Float_toInt" -> builder.convert(MirOp.FPTOSI, arguments[0], MirType.I32)
        "Kotlin_Double_toLong", "Kotlin_Float_toLong" -> builder.convert(MirOp.FPTOSI, arguments[0], MirType.I64)
        "Kotlin_native_int_bits_to_float" -> builder.convert(MirOp.BITCAST, arguments[0], MirType.F32)
        "Kotlin_Worker_invokeCFunction" -> flow.callIndirect(arguments[0], MirType.REF, arguments[1])
        "Kotlin_native_long_bits_to_double" -> builder.convert(MirOp.BITCAST, arguments[0], MirType.F64)
        else -> error("$name is not lowered inline")
    }

    private fun identityHash(value: Int): Int {
        val result = flow.join(Representation.INT)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I32, 0))
        flow.enterFalse(isNull)
        val hash = builder.binary(MirOp.LSHR, heap.state(value), builder.const(MirType.I32, HASH_SHIFT))
        val isMissing = flow.split(builder.compare(IntPredicate.EQ, hash, builder.const(MirType.I32, 0)))
        flow.jump(result, flow.call(program.external(IDENTITY_HASH, HASH), MirType.I32, value))
        flow.enterFalse(isMissing)
        flow.jump(result, hash)
        return flow.place(result)
    }

    private fun stringLength(string: Int): Int = builder.binary(MirOp.LSHR, heap.arrayLength(string), isWide(string))

    private fun isWide(string: Int): Int =
        builder.load(MirType.I32, builder.offset(string, WIDE_OFFSET), Int.SIZE_BYTES, AliasGroup.mask(AliasGroup.LENGTH))

    private fun character(string: Int, index: Int): Int {
        val isWide = isWide(string)
        checkIndex(index, builder.binary(MirOp.LSHR, heap.arrayLength(string), isWide), "ArrayIndexOutOfBoundsException")
        val result = flow.join(Representation.CHAR)
        val data = builder.offset(string, CHARACTERS_OFFSET)
        val isNarrow = flow.split(builder.compare(IntPredicate.EQ, isWide, builder.const(MirType.I32, 0)))
        flow.jump(result, builder.convert(MirOp.ZEXT, builder.load(MirType.I8, builder.index(data, index, 1), 1), MirType.I16))
        flow.enterFalse(isNarrow)
        flow.jump(result, builder.load(MirType.I16, builder.index(data, index, 2), 2))
        return flow.place(result)
    }

    private fun checkIndex(index: Int, length: Int, exception: String) = check(builder.compare(IntPredicate.ULT, index, length), exception)

    private fun check(condition: Int, exception: String) {
        val isInside = flow.split(condition)
        val inside = flow.join()
        flow.jump(inside)
        flow.enterFalse(isInside)
        flow.fail(program.throwers.of(exception))
        flow.place(inside)
    }

    companion object {
        private const val UNCHECKED = "_without_BoundCheck"
        private const val WIDE_OFFSET = 12
        private const val IDENTITY_HASH = "Kotlin_Any_hashCode"
        private const val HASH_SHIFT = 4L
        private val HASH = Signature(listOf(Representation.REFERENCE), Representation.INT)
        private const val CHARACTERS_OFFSET = 16
        private val ARRAY_OPERATIONS = ArrayType.entries.flatMap { type ->
            ArrayOperation.entries.map { "Kotlin_${type.name}_${it.name}" to (type to it) }
        }.toMap()
        private val ELEMENT_ADDRESSES = ArrayType.entries.filter { it.element.isPrimitive }
            .associateBy { "Kotlin_Arrays_get${it.name}AddressOfElement" }
        private val COPIES = ArrayType.entries.mapTo(HashSet()) { "Kotlin_${it.name}_copyImpl" }
        private val COPY = Signature(
            listOf(Representation.REFERENCE, Representation.INT, Representation.REFERENCE, Representation.INT, Representation.INT),
            Representation.UNIT,
        )
        private val OTHERS = setOf(
            "Kotlin_Double_isNaN", "Kotlin_Float_isNaN", "Kotlin_String_getStringLength", "Kotlin_String_get", "Kotlin_Any_getTypeInfo",
            "Kotlin_emptyArray", "Kotlin_Double_toInt", "Kotlin_Float_toInt",
            "Kotlin_Double_toLong", "Kotlin_Float_toLong", "Kotlin_native_int_bits_to_float", "Kotlin_native_long_bits_to_double",
            "Kotlin_Worker_invokeCFunction", IDENTITY_HASH,
        )

        fun isInline(name: String): Boolean =
            name.removeSuffix(UNCHECKED) in ARRAY_OPERATIONS || name in ELEMENT_ADDRESSES || name in COPIES || name in OTHERS || ByteAccess.of(name) != null
    }
}
