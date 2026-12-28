package gg.sona.sora.lower

internal object WindowsConvention : ForeignConvention {
    private val REGISTER_SIZES = setOf(1L, 2L, 4L, 8L)

    override val extendsIntegers: Boolean get() = false

    override fun passing(parameters: List<ForeignType>, result: ForeignType): ForeignPassing = ForeignPassing(parameters.map(::carrier), carrier(result))

    private fun carrier(type: ForeignType): ForeignCarrier = when (val size = type.layout?.size) {
        null -> ForeignCarrier.of(type)
        in REGISTER_SIZES -> ForeignCarrier.direct(ForeignType.register(size))
        else -> ForeignCarrier.POINTER
    }
}
