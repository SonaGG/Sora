package gg.sona.sora.fuzz.generate

class StaticWriter(private val program: Program, private val expressions: Expressions, private val lines: Lines, private val statements: Statements) {
    private val choices = program.choices
    private val literals = expressions.literals

    fun properties(owner: String, count: IntRange, order: Int, instances: Type? = null): List<Variable> {
        val own = ArrayList<Variable>()
        program.measured(COST) {
            repeat(choices.count(count)) {
                val type = if (instances != null && choices.chance(30)) instances else program.type()
                val isMutable = choices.chance(50)
                val name = program.name("global")
                val scope = Scope(null, isSuspending = false, weight = 1, order, variables = program.globals + own)
                val value = if (type == instances) literals.of(type) else expressions.of(type, scope, 3)
                lines.add("${if (isMutable) "var" else "val"} $name: ${type.name} = $value")
                own.add(Variable("$owner$name", type, isMutable))
            }
        }
        return own
    }

    fun members(owner: String, instances: Type? = null): List<Variable> {
        val own = properties(owner, 1..5, program.order(), instances)
        if (choices.chance(35)) {
            lines.block("init {") {
                program.measured(COST) {
                    statements.block(Scope(null, isSuspending = false, weight = 1, program.order(), variables = program.globals + own), 1..3, 1)
                }
            }
        }
        return own
    }

    private companion object {
        const val COST = 1000
    }
}
