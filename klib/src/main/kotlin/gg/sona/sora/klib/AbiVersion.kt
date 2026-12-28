package gg.sona.sora.klib

data class AbiVersion(val major: Int, val minor: Int, val patch: Int) : Comparable<AbiVersion> {
    override fun compareTo(other: AbiVersion): Int = compareValuesBy(this, other, { it.major }, { it.minor }, { it.patch })

    override fun toString(): String = "$major.$minor.$patch"

    companion object {
        fun parse(text: String): AbiVersion {
            val parts = text.split('.').map { it.toIntOrNull() ?: throw MalformedKlibException("Invalid ABI version $text") }
            return when (parts.size) {
                1 -> AbiVersion(0, parts[0], 0)
                3 -> AbiVersion(parts[0], parts[1], parts[2])
                else -> throw MalformedKlibException("Invalid ABI version $text")
            }
        }
    }
}
