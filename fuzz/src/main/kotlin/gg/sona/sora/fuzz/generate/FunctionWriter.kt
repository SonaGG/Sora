package gg.sona.sora.fuzz.generate

class FunctionWriter(private val program: Program, private val expressions: Expressions, private val lines: Lines, private val statements: Statements) {
    private val choices = program.choices

    fun write(owner: String) {
        val isSuspending = choices.chance(35)
        val name = program.name("function")
        val function = FunctionModel("$owner$name", List(choices.count(0..4)) { program.type() }, program.type(), program.order(), isSuspending)
        val parameters = function.parameters.mapIndexed { index, type -> Variable("a$index", type) }
        val isInline = !isSuspending && parameters.none { it.type.kind == Kind.FUNCTION } && choices.chance(25)
        val modifier = if (isSuspending) "suspend " else if (isInline) "inline " else ""
        val request = if (isInline) "" else request()
        program.allowsFunctions = !isInline
        lines.block("$request${modifier}fun $name(${parameters.joinToString { "${it.name}: ${it.type.name}" }}): ${function.result.name} {") {
            function.cost = program.measured(COST) {
                val scope = Scope(function.result, isSuspending, weight = 1, function.order, variables = program.globals + parameters)
                statements.block(scope, 0..6, 2)
                lines.add("return ${expressions.of(function.result, scope, 4)}")
            }.second
        }
        program.allowsFunctions = true
        program.functions.add(function)
    }

    fun request(): String = when (choices.next(8)) {
        6 -> "@NeverInline "
        7 -> "@ForceInline "
        else -> ""
    }

    private companion object {
        const val COST = 1500
    }
}
