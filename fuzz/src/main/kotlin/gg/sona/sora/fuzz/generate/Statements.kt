package gg.sona.sora.fuzz.generate

class Statements(private val program: Program, private val expressions: Expressions, private val lines: Lines) {
    private val choices = program.choices
    private val loops = LoopStatements(program, expressions, lines, this)
    private val updates = UpdateStatements(program, expressions, lines)
    private val kernels = KernelStatements(program, expressions, lines)

    fun block(scope: Scope, count: IntRange, depth: Int) {
        repeat(choices.count(count)) { add(scope, depth) }
    }

    fun add(scope: Scope, depth: Int) {
        if (!program.spend(scope.weight * 2)) return
        when (choices.next(20)) {
            0, 1, 2 -> declare(scope)
            3, 4 -> trace(scope)
            5, 6, 7, 8 -> updates.add(scope)
            9 -> branch(scope, depth)
            10, 11, 12 -> if (depth > 0) loops.add(scope, depth) else updates.add(scope)
            13 -> if (depth > 0) attempt(scope, depth) else trace(scope)
            14 -> leave(scope)
            15 -> if (depth > 0) matched(scope, depth) else trace(scope)
            16 -> kernels.add(scope)
            17 -> if (depth > 0 && program.allowsFunctions) function(scope, depth) else declare(scope)
            18 -> launched(scope)
            else -> if (depth > 0) sequence(scope, depth) else trace(scope)
        }
    }

    fun trace(scope: Scope) {
        lines.add("trace(text(${expressions.of(program.type(), scope, 3)}))")
    }

    private fun declare(scope: Scope) {
        val type = program.type()
        val isMutable = choices.chance(60)
        val variable = Variable(program.name("v"), type, isMutable)
        lines.add("${if (isMutable) "var" else "val"} ${variable.name}: ${type.name} = ${expressions.of(type, scope, 3)}")
        scope.add(variable)
    }

    private fun branch(scope: Scope, depth: Int) {
        lines.block("if (${expressions.of(Type.BOOLEAN, scope, 2)}) {") { block(scope.nested(), 1..3, depth - 1) }
        if (choices.chance(50)) lines.block("else {") { block(scope.nested(), 1..3, depth - 1) }
    }

    private fun attempt(scope: Scope, depth: Int) {
        lines.block("try {") { block(scope.nested(), 1..4, depth - 1) }
        val hasCatch = choices.chance(75)
        if (hasCatch) {
            val name = program.name("e")
            lines.block("catch ($name: ${choices.pick(CAUGHT)}) {") {
                lines.add("trace(describe($name))")
                block(scope.nested(), 0..2, depth - 1)
            }
        }
        if (!hasCatch || choices.chance(50)) lines.block("finally {") { block(scope.nested(), 1..2, depth - 1) }
    }

    private fun leave(scope: Scope) {
        val condition = expressions.of(Type.BOOLEAN, scope, 2)
        val action = when (choices.next(4)) {
            0 -> scope.labels.takeIf { it.isNotEmpty() }?.let { "break@${choices.pick(it)}" }
            1 -> scope.labels.takeIf { it.isNotEmpty() }?.let { "continue@${choices.pick(it)}" }
            2 -> scope.returned?.let { "return ${expressions.of(it, scope, 2)}" }
            else -> null
        } ?: choices.pick(FAILURES)
        lines.add("if ($condition) $action")
    }

    private fun matched(scope: Scope, depth: Int) {
        val name = program.name("w")
        val type = choices.pick(listOf(Type(Kind.ANY), Type.INT, Type.STRING, Type(Kind.CHAR)))
        lines.block("when (val $name: ${type.name} = same<${type.name}>(${expressions.of(type, scope, 2)})) {") {
            val labels = if (type.kind == Kind.ANY) CHECKS.shuffled(choices) else List(choices.count(1..5)) { expressions.literals.of(type) }.distinct()
            for (label in labels) {
                lines.block("$label -> {") {
                    val inner = scope.nested()
                    CHECKED[label]?.let { inner.add(Variable(name, it)) }
                    block(inner, 1..2, depth - 1)
                }
            }
            lines.block("else -> {") { block(scope.nested(), 1..2, depth - 1) }
        }
    }

    private fun <T> List<T>.shuffled(choices: Choices): List<T> {
        val start = choices.next(size)
        return (drop(start) + take(start)).take(choices.count(1..size))
    }

    private fun function(scope: Scope, depth: Int) {
        val result = program.scalar()
        val parameter = Variable(program.name("b"), program.scalar())
        val name = program.name("local")
        lines.block("fun $name(${parameter.name}: ${parameter.type.name}): ${result.name} {") {
            val inner = Scope(result, isSuspending = false, scope.weight * 3, scope.order, variables = scope.variables + parameter)
            block(inner, 1..3, depth - 1)
            lines.add("return ${expressions.of(result, inner, 2)}")
        }
        repeat(choices.count(1..3)) { lines.add("trace(text($name(${expressions.of(parameter.type, scope, 1)})))") }
    }

    private fun launched(scope: Scope) {
        val type = program.scalar()
        lines.add("trace(text(launch<${type.name}> { ${expressions.of(type, scope.suspending(), 4)} }))")
    }

    private fun sequence(scope: Scope, depth: Int) {
        val type = program.scalar()
        lines.block("trace(text(sequence<${type.name}> {", "}.take(${choices.next(12)}).toList()))") { block(scope.yielding(type), 2..5, depth - 1) }
    }

    private companion object {
        val CAUGHT = listOf("Exception", "RuntimeException", "ArithmeticException", "IndexOutOfBoundsException", "IllegalStateException", "Throwable")
        val FAILURES = listOf("throw IllegalStateException(\"state\")", "error(\"failed\")", "throw Failure(3)", "throw IndexOutOfBoundsException()")
        val CHECKED = mapOf("is Int" to Type.INT, "is String" to Type.STRING, "is Double" to Type(Kind.DOUBLE), "is UInt" to Type(Kind.UINT), "is Boolean" to Type.BOOLEAN, "is Long" to Type(Kind.LONG))
        val CHECKS = CHECKED.keys.toList()
    }
}
