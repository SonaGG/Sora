package gg.sona.sora.lower

internal object TraceName {
    const val ANONYMOUS = "<anonymous>"
    private const val UNOWNED = "local"
    private const val UNNAMED = "<no name provided>"
    private val LOCAL_NUMBERS = Regex("(#\\d+)+$")
    private val ACCESSOR = Regex("""[^./]+\.(<[gs]et-[^>]+>)$""")

    fun of(declaration: Declaration): String {
        if (!declaration.isLocal) return of(declaration.name)
        val path = declaration.name.replace(LOCAL_NUMBERS, "")
        val container = declaration.owner?.let(::of) ?: if (path == UNOWNED) declaration.source.packageName else of(path)
        return "$container.${declaration.simpleName.takeIf { it != UNNAMED } ?: ANONYMOUS}"
    }

    fun of(name: String): String {
        val named = if (name.lastOrNull()?.isDigit() == true) name.replace(LOCAL_NUMBERS, ".$ANONYMOUS") else name
        return (if (named.endsWith('>')) named.replace(ACCESSOR, "$1") else named).replace('/', '.').removePrefix(".")
    }
}
