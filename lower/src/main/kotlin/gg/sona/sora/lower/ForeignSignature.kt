package gg.sona.sora.lower

internal class ForeignSignature(val parameters: List<ForeignType>, val result: ForeignType) {
    val key: List<Any?> get() = parameters.map { it.key } + listOf(result.key)
}
