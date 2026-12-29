package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal object SystemVConvention : ForeignConvention {
    private const val INTEGER_REGISTERS = 6
    private const val VECTOR_REGISTERS = 8
    private const val WORD = 8
    private const val LARGEST = 2L * WORD
    private const val STRUCT = "kotlinx.cinterop.internal/CStruct"

    override val extendsIntegers: Boolean get() = true

    override fun passing(parameters: List<ForeignType>, result: ForeignType): ForeignPassing {
        val returned = if (result.layout == null) ForeignCarrier.of(result) else registers(result) ?: ForeignCarrier.POINTER
        var integers = INTEGER_REGISTERS - if (returned.mode == ForeignMode.POINTER) 1 else 0
        var vectors = VECTOR_REGISTERS
        val carriers = parameters.map { type ->
            val carrier = if (type.layout == null) ForeignCarrier.of(type) else registers(type) ?: return@map ForeignCarrier.COPY
            val floating = carrier.types.count(::isFloating)
            val fits = carrier.types.size - floating <= integers && floating <= vectors
            if (!fits && type.layout != null) return@map ForeignCarrier.COPY
            integers = maxOf(0, integers - carrier.types.size + floating)
            vectors = maxOf(0, vectors - floating)
            carrier
        }
        return ForeignPassing(carriers, returned)
    }

    private fun isFloating(type: MirType): Boolean = type == MirType.F32 || type == MirType.F64 || type == MirType.V128

    private fun registers(type: ForeignType): ForeignCarrier? {
        val size = checkNotNull(type.layout).size
        if (size > LARGEST) return null
        val declaration = checkNotNull(type.declaration)
        val shape = Annotations.argument(declaration, STRUCT)?.let { StructureParser(it).parse() }
        if (shape == null || shape.size.toLong() != size) throw UnsupportedFeatureException("${declaration.name} by value")
        if (shape.fields.any { it.offset % it.size != 0 }) return null
        val words = shape.fields.groupBy { it.offset / WORD }
        val types = List(words.size) { index ->
            val fields = words[index] ?: throw UnsupportedFeatureException("${declaration.name} by value")
            if (fields.all(StructureField::isFloating)) MirType.F64 else MirType.I64
        }
        if (types.isEmpty()) throw UnsupportedFeatureException("${declaration.name} by value")
        return ForeignCarrier.direct(*types.toTypedArray())
    }
}
