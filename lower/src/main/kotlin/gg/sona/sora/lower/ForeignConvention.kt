package gg.sona.sora.lower

internal interface ForeignConvention {
    val extendsIntegers: Boolean

    fun passing(parameters: List<ForeignType>, result: ForeignType): ForeignPassing
}
