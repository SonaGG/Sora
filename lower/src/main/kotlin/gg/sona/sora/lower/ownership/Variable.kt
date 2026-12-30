package gg.sona.sora.lower.ownership

internal class Variable(val name: String?, val type: ValueType, val site: Site, val isMutable: Boolean = false) {
    var received: Mode? = null
}
