package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class Arm64Convention(override val extendsIntegers: Boolean) : ForeignConvention {
    override val marksTarget: Boolean get() = true

    override fun passing(parameters: List<ForeignType>, result: ForeignType): ForeignPassing = ForeignPassing(parameters.map(::carrier), carrier(result))

    private fun carrier(type: ForeignType): ForeignCarrier {
        val size = (type.layout ?: return ForeignCarrier.of(type)).size
        val shape = if (size > LARGEST_VECTORS) null else StructureShape.of(type)
        if (shape != null) vectors(shape)?.let { return ForeignCarrier.direct(it) }
        if (size > LARGEST_WORDS) return ForeignCarrier.POINTER
        if (shape != null && shape.alignment > Long.SIZE_BYTES) throw UnsupportedFeatureException("${type.declaration?.name} by value")
        return ForeignCarrier.direct(if (size > Long.SIZE_BYTES) MirType.I64_2 else MirType.I64)
    }

    private fun vectors(shape: StructureShape): MirType? {
        val element = shape.fields.firstOrNull()?.size ?: return null
        val isUniform = shape.fields.all { it.isFloating && it.size == element && it.offset % element == 0 }
        val covered = shape.fields.distinctBy(StructureField::offset).size * element
        if (!isUniform || covered != shape.size) return null
        return (if (element == Float.SIZE_BYTES) FLOATS else DOUBLES).getOrNull(shape.size / element - 1)
    }

    private companion object {
        const val LARGEST_WORDS = 2L * Long.SIZE_BYTES
        const val LARGEST_VECTORS = 4L * Double.SIZE_BYTES
        val FLOATS = listOf(MirType.F32, MirType.F32_2, MirType.F32_3, MirType.F32_4)
        val DOUBLES = listOf(MirType.F64, MirType.F64_2, MirType.F64_3, MirType.F64_4)
    }
}
