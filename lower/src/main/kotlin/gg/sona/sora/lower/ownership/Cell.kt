package gg.sona.sora.lower.ownership

internal class Cell(val name: String?, val type: ValueType, val site: Site, val access: Mode, val parent: Cell? = null) {
    val fields = LinkedHashMap<String, Cell>()
    var depth = 0
    var isParameter = false
    var ending: String? = null
    var owner: Spot? = null
    var isClosed = false
    var description: String? = null
    val origin: Pair<String, Site> get() = (if (access.isBorrow) "borrowed" else if (isParameter) "received" else "created") to site

    fun describe(): String = description ?: if (name == null) "the ${type.name.substringAfterLast('.')} created here" else "`$name`"
}
