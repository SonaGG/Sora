package gg.sona.sora.conformance

class KlibVariant(val name: String, arguments: () -> List<String>) {
    val arguments: List<String> by lazy(arguments)

    companion object {
        fun language(version: String): List<String> = listOf("-language-version", version, "-api-version", version)
    }
}
