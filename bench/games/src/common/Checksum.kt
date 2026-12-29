package gg.sona.sora.games.common

class Checksum {
    var value = 1469598103934665603L
        private set

    fun add(number: Int) {
        value = (value xor number.toLong()) * 1099511628211L
    }

    fun add(number: Long) {
        add(number.toInt())
        add((number ushr 32).toInt())
    }

    fun add(number: Float) = add(number.toRawBits())

    fun add(text: String) = add(text.hashCode())

    override fun toString() = value.toULong().toString(16).padStart(16, '0')
}
