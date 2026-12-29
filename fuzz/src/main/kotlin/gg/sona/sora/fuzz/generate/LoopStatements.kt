package gg.sona.sora.fuzz.generate

class LoopStatements(private val program: Program, private val expressions: Expressions, private val lines: Lines, private val statements: Statements) {
    private val choices = program.choices

    fun add(scope: Scope, depth: Int) {
        when (choices.next(9)) {
            0, 1, 2 -> counted(scope, depth)
            3 -> edge(scope, depth)
            4, 5 -> collection(scope, depth)
            6 -> conditional(scope, depth)
            7 -> repeated(scope, depth)
            else -> indexed(scope, depth)
        }
    }

    private fun counted(scope: Scope, depth: Int) {
        val iterations = choices.pick(listOf(3, 1, 5, 8, 20))
        val start = "small(${expressions.of(Type.INT, scope, 1)})"
        val step = if (choices.chance(40)) " step ${choices.pick(listOf("1", "2", "3", "7", "(small(${expressions.of(Type.INT, scope, 1)}) + 1)", "small(${expressions.of(Type.INT, scope, 1)})"))}" else ""
        val range = when (choices.next(4)) {
            0 -> "$start..$iterations"
            1 -> "$start until $iterations"
            2 -> "$iterations downTo $start"
            else -> "0..<$iterations"
        }
        loop("$range$step", Type.INT, iterations + 1, scope, depth)
    }

    private fun edge(scope: Scope, depth: Int) {
        val (range, type) = choices.pick(EDGES)
        loop(range, type, 4, scope, depth)
    }

    private fun collection(scope: Scope, depth: Int) {
        val iterable = scope.variables.filter { !it.type.isNullable && (it.type.kind == Kind.LIST || it.type.kind == Kind.MUTABLE_LIST || it.type.kind == Kind.ARRAY || it.type == Type.STRING) }
        if (iterable.isEmpty()) return counted(scope, depth)
        val source = choices.pick(iterable)
        val element = source.type.argument ?: Type(Kind.CHAR)
        when (choices.next(3)) {
            0 -> loop(source.name, element, 12, scope, depth)
            1 -> loop("${source.name}.indices", Type.INT, 12, scope, depth)
            else -> {
                val label = program.name("loop")
                val index = Variable(program.name("i"), Type.INT)
                val value = Variable(program.name("x"), element)
                val inner = scope.loop(12, label)
                inner.add(index)
                inner.add(value)
                lines.block("$label@ for ((${index.name}, ${value.name}) in ${source.name}.withIndex()) {") { statements.block(inner, 1..3, depth - 1) }
            }
        }
    }

    private fun loop(source: String, type: Type, iterations: Int, scope: Scope, depth: Int) {
        val label = program.name("loop")
        val variable = Variable(program.name("i"), type)
        val inner = scope.loop(iterations, label)
        inner.add(variable)
        lines.block("$label@ for (${variable.name} in $source) {") { statements.block(inner, 1..4, depth - 1) }
    }

    private fun conditional(scope: Scope, depth: Int) {
        val label = program.name("loop")
        val counter = program.name("c")
        val limit = choices.pick(listOf(2, 5, 9))
        lines.add("var $counter = 0")
        val inner = scope.loop(limit, label)
        inner.add(Variable(counter, Type.INT))
        val condition = expressions.of(Type.BOOLEAN, scope, 2)
        if (choices.chance(60)) {
            lines.block("$label@ while ($counter++ < $limit && $condition) {") { statements.block(inner, 1..4, depth - 1) }
        } else {
            lines.block("$label@ do {", "} while ($counter++ < $limit && $condition)") { statements.block(inner, 1..4, depth - 1) }
        }
    }

    private fun repeated(scope: Scope, depth: Int) {
        val count = choices.pick(listOf(2, 4, 10))
        val variable = Variable(program.name("r"), Type.INT)
        val inner = scope.repeated(count)
        inner.add(variable)
        lines.block("repeat($count) { ${variable.name} ->") { statements.block(inner, 1..3, depth - 1) }
    }

    private fun indexed(scope: Scope, depth: Int) {
        val arrays = scope.variables.filter { !it.type.isNullable && (it.type.kind == Kind.ARRAY || it.type.kind == Kind.MUTABLE_LIST) }
        if (arrays.isEmpty()) return counted(scope, depth)
        val array = choices.pick(arrays)
        val offset = choices.pick(listOf("", " - 1", " + 1", " + 2"))
        val label = program.name("loop")
        val index = Variable(program.name("i"), Type.INT)
        val inner = scope.loop(12, label)
        inner.add(index)
        lines.block("$label@ for (${index.name} in ${choices.next(3)}..${choices.pick(listOf("4", "${array.name}.size", "${array.name}.lastIndex"))}) {") {
            lines.add("${array.name}[${index.name}$offset] = ${expressions.of(checkNotNull(array.type.argument), inner, 2)}")
            statements.block(inner, 0..2, depth - 1)
        }
    }

    private companion object {
        val EDGES = listOf(
            "Int.MAX_VALUE - 3..Int.MAX_VALUE" to Type.INT, "Int.MIN_VALUE + 2 downTo Int.MIN_VALUE" to Type.INT,
            "Int.MAX_VALUE - 5..Int.MAX_VALUE step 3" to Type.INT, "Int.MIN_VALUE..Int.MAX_VALUE step 1500000000" to Type.INT,
            "Long.MAX_VALUE - 2..Long.MAX_VALUE" to Type(Kind.LONG), "Long.MIN_VALUE + 7 downTo Long.MIN_VALUE step 3L" to Type(Kind.LONG),
            "2147483646L..2147483649L" to Type(Kind.LONG), "4294967294u..UInt.MAX_VALUE" to Type(Kind.UINT), "2147483646u..2147483649u" to Type(Kind.UINT),
            "3u downTo 0u" to Type(Kind.UINT), "ULong.MAX_VALUE - 2uL..ULong.MAX_VALUE" to Type(Kind.ULONG), "'\\ufffd'..'\\uffff'" to Type(Kind.CHAR),
            "'d' downTo 'a'" to Type(Kind.CHAR), "3..1" to Type.INT, "0 until Int.MIN_VALUE" to Type.INT, "'a'..'g' step 3" to Type(Kind.CHAR),
        )
    }
}
