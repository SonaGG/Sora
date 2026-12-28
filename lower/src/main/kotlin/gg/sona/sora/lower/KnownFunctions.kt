package gg.sona.sora.lower

internal class KnownFunctions(private val resolver: Resolver) {
    private val any = resolver.classNamed("kotlin", "Any")
    private val toStrings = arrayOfNulls<Declaration>(Representation.entries.size)

    val toString: Declaration = any.functions.first { it.name == "kotlin/Any.toString" }

    val equals: Declaration = any.functions.first { it.name == "kotlin/Any.equals" }

    val concatenate: Declaration by lazy {
        resolver.classNamed("kotlin", "String").functions.first { it.name == "kotlin/String.plusImpl" }
    }

    fun toString(representation: Representation): Declaration = toStrings[representation.ordinal] ?: run {
        val owner = resolver.classNamed("kotlin", checkNotNull(representation.className))
        checkNotNull(resolver.implementation(owner, toString)).also { toStrings[representation.ordinal] = it }
    }
}
