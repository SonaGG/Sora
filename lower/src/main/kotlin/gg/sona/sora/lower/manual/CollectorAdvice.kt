package gg.sona.sora.lower.manual

internal object CollectorAdvice {
    private const val CLASS = "Annotate the class with @Owned and close its objects, make it a value class, or create the object once in a top-level property."
    private const val NUMBERS = "Use a NativeBuffer."
    private const val TEXT = "Use a TextBuffer to build and print text."
    private const val RUNTIME = "Use a function that creates nothing."
    private val ADVICE = listOf(
        "creates a lambda" to "Pass the lambda to an inline function or to a parameter with @Borrowed.",
        "creates the state of a suspending function" to "Keep the state in an @Owned class and advance it with a normal function.",
        "creates kotlin/String" to TEXT,
        "creates kotlin.text/" to TEXT,
        "creates kotlin/CharArray" to TEXT,
        "creates kotlin/Array" to "Use a NativeBuffer of numbers or value classes.",
        "creates gg.sona.sora/Weak" to "Keep an index or an id instead of a Weak.",
        "creates kotlin.collections/" to NUMBERS,
        "creates kotlin.ranges/" to "Pass the first and the last number instead of a range.",
        "changes a variable" to "Pass the lambda to an inline function, or keep the variable in an @Owned class.",
        "keeps a number" to "Give the function a result type that is a number instead of a type parameter.",
        "calls " to RUNTIME,
    )
    private val BOXES = setOf("Boolean", "Char", "Byte", "Short", "Int", "Long", "Float", "Double", "UByte", "UShort", "UInt", "ULong").mapTo(HashSet()) { "creates kotlin/$it" }

    fun of(actions: List<String>): List<String> {
        val advice = actions.map(::of).distinct()
        return if (TEXT in advice) listOf(TEXT) else advice
    }

    private fun of(action: String): String = when {
        action in BOXES -> "Keep the number in a variable of its own type, not as Any, a nullable type or a type parameter."
        action.startsWith("creates kotlin/") && action.endsWith("Array") && action != "creates kotlin/CharArray" && action != "creates kotlin/Array" -> NUMBERS
        else -> ADVICE.firstOrNull { action.startsWith(it.first) }?.second ?: CLASS
    }
}
