package gg.sona.sora.lower

internal interface ForeignConvention {
    val extendsIntegers: Boolean

    val marksTarget: Boolean get() = false

    fun passing(parameters: List<ForeignType>, result: ForeignType): ForeignPassing
}
