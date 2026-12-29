package gg.sona.sora.fuzz.generate

class TextExpressions(private val program: Program, private val expressions: Expressions) {
    private val choices = program.choices

    fun of(scope: Scope, depth: Int): String {
        val text = { "(${expressions.of(Type.STRING, scope, depth - 1)})" }
        val number = { expressions.of(Type.INT, scope, depth - 1) }
        return when (choices.next(12)) {
            0, 1 -> "(${text()} + ${text()})"
            2, 3 -> template(scope, depth)
            4 -> "${text()}.${choices.pick(CHANGES)}"
            5 -> "${text()}.${choices.pick(PARTS)}(small(${number()}))"
            6 -> "(${expressions.of(program.scalar(), scope, depth - 1)}).toString()"
            7 -> "text(${expressions.of(program.type(1), scope, depth - 1)})"
            8 -> "(${expressions.of(Type(Kind.LIST, program.scalar()), scope, depth - 1)}).joinToString(${text()}.take(2))"
            9 -> "buildString { append(${text()}); append(${expressions.of(program.scalar(), scope, depth - 1)}); insert(0, ${text()}) }"
            10 -> "${text()}.substring(small(${number()}), small(${number()}))"
            else -> "${text()}.replace(${text()}, ${text()}).take(30)"
        }
    }

    private fun template(scope: Scope, depth: Int): String {
        val parts = List(choices.count(1..3)) { "\${${expressions.of(program.scalar(), scope, depth - 1)}}" }
        return parts.joinToString("-", "\"", "\"")
    }

    private companion object {
        val CHANGES = listOf("uppercase()", "lowercase()", "reversed()", "trim()", "padStart(6, '*')", "repeat(2)", "filter { it > 'b' }", "toList().sorted().toString()", "encodeToByteArray().decodeToString()")
        val PARTS = listOf("take", "drop", "takeLast", "dropLast", "substring")
    }
}
