package gg.sona.sora.lower

internal class KnownFunctions(private val resolver: Resolver) {
    private val any = resolver.classNamed("kotlin", "Any")
    private val toStrings = HashMap<Representation, Declaration?>()

    val toString: Declaration = any.functions.first { it.name == "kotlin/Any.toString" }

    val equals: Declaration = any.functions.first { it.name == "kotlin/Any.equals" }

    val hashCode: Declaration = any.functions.first { it.name == "kotlin/Any.hashCode" }

    val identityMembers: Set<Declaration> = setOf(equals, hashCode)

    val throwable: Declaration = resolver.classNamed("kotlin", "Throwable")

    val describeThrowable: Declaration by lazy { throwable.functions.first { it.name == "kotlin/Throwable.dumpStackTrace" } }

    val throwableMessage: Declaration by lazy {
        throwable.functions.first { it.name == "kotlin/Throwable.message.<get-message>" }
    }

    val callableName: Declaration by lazy { ofCallable("name") }

    val callableReturnType: Declaration by lazy { ofCallable("returnType") }

    val concatenate: Declaration by lazy {
        resolver.classNamed("kotlin", "String").functions.first { it.name == "kotlin/String.plusImpl" }
    }

    fun contentToString(array: String): Declaration = resolver.topLevelFunction("kotlin.collections", "contentToString${ofArray(array)}")

    fun contentEquals(array: String): Declaration {
        val name = if (array == ArrayType.Array.className) "kotlin.Array<out|0:0>?" else "${array.replace('/', '.')}?"
        val parameters = if (array == ArrayType.Array.className) "{0§<kotlin.Any?>}" else "{}"
        return resolver.topLevelFunction("kotlin.collections", "contentEquals@$name($name)$parameters")
    }

    fun contentHashCode(array: String): Declaration = resolver.topLevelFunction("kotlin.collections", "contentHashCode${ofArray(array)}")

    private fun ofArray(array: String): String =
        if (array == ArrayType.Array.className) "@kotlin.Array<out|0:0>?(){0§<kotlin.Any?>}" else "@${array.replace('/', '.')}?(){}"

    fun toString(representation: Representation): Declaration? = toStrings.getOrPut(representation) {
        resolver.implementation(classOf(representation), toString)?.takeIf { it !== toString }
    }

    fun hashCode(representation: Representation): Declaration = checkNotNull(resolver.implementation(classOf(representation), hashCode))

    private fun ofCallable(property: String): Declaration =
        resolver.classNamed("kotlin.reflect", "KCallable").functions.first { it.name == "kotlin.reflect/KCallable.$property.<get-$property>" }

    private fun classOf(representation: Representation): Declaration =
        representation.valueClass ?: resolver.classNamed("kotlin", checkNotNull(representation.kind.className))
}
