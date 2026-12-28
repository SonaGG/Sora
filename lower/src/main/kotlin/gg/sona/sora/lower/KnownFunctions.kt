package gg.sona.sora.lower

internal class KnownFunctions(private val resolver: Resolver) {
    private val any = resolver.classNamed("kotlin", "Any")
    private val toStrings = HashMap<Representation, Declaration?>()

    val toString: Declaration = any.functions.first { it.name == "kotlin/Any.toString" }

    val equals: Declaration = any.functions.first { it.name == "kotlin/Any.equals" }

    val throwableMessage: Declaration by lazy {
        resolver.classNamed("kotlin", "Throwable").functions.first { it.name == "kotlin/Throwable.message.<get-message>" }
    }

    val concatenate: Declaration by lazy {
        resolver.classNamed("kotlin", "String").functions.first { it.name == "kotlin/String.plusImpl" }
    }

    fun contentToString(array: String): Declaration = resolver.topLevelFunction("kotlin.collections", "contentToString${ofArray(array)}")

    fun contentHashCode(array: String): Declaration = resolver.topLevelFunction("kotlin.collections", "contentHashCode${ofArray(array)}")

    private fun ofArray(array: String): String =
        if (array == ArrayType.Array.className) "@kotlin.Array<out|0:0>?(){0§<kotlin.Any?>}" else "@${array.replace('/', '.')}?(){}"

    fun toString(representation: Representation): Declaration? = toStrings.getOrPut(representation) {
        val owner = representation.valueClass ?: resolver.classNamed("kotlin", checkNotNull(representation.kind.className))
        resolver.implementation(owner, toString)?.takeIf { it !== toString }
    }
}
