package gg.sona.sora.fuzz.generate

class ProgramWriter(choices: Choices, private val packageName: String) {
    private val program = Program(choices)
    private val lines = Lines()
    private val expressions = Expressions(program)
    private val statements = Statements(program, expressions, lines)
    private val classes = ClassWriter(program, expressions, lines, statements)
    private val choices = program.choices

    fun write(): String {
        lines.add(Preamble.of(packageName))
        program.measured(GLOBAL_COST) {
            repeat(choices.count(0..3)) { classes.hierarchy(null) }
            repeat(choices.count(0..3)) { global() }
        }
        repeat(choices.count(0..5)) { function() }
        lines.block("fun entry() {") {
            val isGuarded = choices.next(20) != 19
            if (isGuarded) lines.block("try {", "} catch (e: Throwable) { trace(describe(e)) }") { body() } else body()
            for (variable in program.globals) lines.add("trace(text(${variable.name}))")
            lines.add("finish()")
        }
        return lines.toString()
    }

    private fun body() {
        program.measured(MAIN_COST) {
            statements.block(Scope(null, isSuspending = false, weight = 1, Int.MAX_VALUE, variables = program.globals), 1..14, 3)
        }
    }

    private fun global() {
        val type = program.type()
        val isMutable = choices.chance(50)
        val variable = Variable(program.name("global"), type, isMutable)
        val scope = Scope(null, isSuspending = false, weight = 1, 0, variables = program.globals)
        lines.add("${if (isMutable) "var" else "val"} ${variable.name}: ${type.name} = ${expressions.of(type, scope, 2)}")
        program.globals.add(variable)
    }

    private fun function() {
        val isSuspending = choices.chance(35)
        val function = FunctionModel(program.name("function"), List(choices.count(0..4)) { program.type() }, program.type(), program.order(), isSuspending)
        val parameters = function.parameters.mapIndexed { index, type -> Variable("a$index", type) }
        val modifier = if (isSuspending) "suspend " else if (parameters.none { it.type.kind == Kind.FUNCTION } && choices.chance(25)) "inline " else ""
        program.allowsFunctions = modifier != "inline "
        lines.block("${modifier}fun ${function.name}(${parameters.joinToString { "${it.name}: ${it.type.name}" }}): ${function.result.name} {") {
            function.cost = program.measured(FUNCTION_COST) {
                val scope = Scope(function.result, isSuspending, weight = 1, function.order, variables = program.globals + parameters)
                statements.block(scope, 0..6, 2)
                lines.add("return ${expressions.of(function.result, scope, 4)}")
            }.second
        }
        program.allowsFunctions = true
        program.functions.add(function)
    }

    private companion object {
        const val GLOBAL_COST = 2000
        const val FUNCTION_COST = 1500
        const val MAIN_COST = 15_000
    }
}
