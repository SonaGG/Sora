package gg.sona.sora.codegen

internal object StableHash {
    private const val SEED = -0x340d631b7bdddcdbL
    private const val PRIME = 0x100000001b3L
    private const val RADIX = 36

    fun add(hash: Long, value: Int): Long = (hash xor value.toLong()) * PRIME

    fun of(text: String): Long = text.fold(SEED) { hash, character -> add(hash, character.code) }

    fun of(bytes: ByteArray): Long = bytes.fold(SEED) { hash, byte -> add(hash, byte.toInt()) }

    fun text(hash: Long): String = hash.toULong().toString(RADIX)

    fun bucket(text: String, count: Int): Int = (of(text) ushr 32).toInt().mod(count)
}
