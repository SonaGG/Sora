package gg.sona.sora.lower

internal data class KnownObject(val type: Int, val fields: Map<Int, KnownObject>) {
    private val hash = 31 * type + fields.hashCode()

    override fun hashCode(): Int = hash
}
