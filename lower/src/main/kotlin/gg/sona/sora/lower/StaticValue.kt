package gg.sona.sora.lower

internal class StaticValue(val kind: ValueKind, val bits: Long) {
    val isNull: Boolean get() = this === NULL

    companion object {
        val NULL = StaticValue(ValueKind.REFERENCE, 0)
    }
}
