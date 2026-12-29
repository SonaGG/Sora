package gg.sona.sora.fuzz.generate

class ProgramWriter(choices: Choices, private val packageName: String) {
    private val program = Program(choices)
    private val lines = Lines()
    private val expressions = Expressions(program)
    private val statements = Statements(program, expressions, lines)
    private val functions = FunctionWriter(program, expressions, lines, statements)
    private val classes = ClassWriter(program, expressions, lines, statements, functions)
    private val statics = StaticWriter(program, expressions, lines, statements)
    private val choices = program.choices

    fun write(): String {
        lines.add(Preamble.of(packageName))
        repeat(choices.count(0..12)) { declaration() }
        lines.block("fun entry() {") {
            repeat(choices.count(1..6)) { section() }
            for (variable in program.globals) lines.add("trace(text(${variable.name}))")
            lines.add("finish()")
        }
        return lines.toString()
    }

    private fun section() {
        val content = {
            program.measured(MAIN_COST) {
                statements.block(Scope(null, isSuspending = false, weight = 1, Int.MAX_VALUE, variables = program.globals), 1..8, 3)
            }
            Unit
        }
        if (choices.next(60) != 59) return lines.block("try {", "} catch (e: Throwable) { trace(describe(e)) }", content)
        lines.block("run {", content = content)
    }

    private fun declaration() {
        when (choices.next(8)) {
            0, 1, 2 -> functions.write("")
            3, 4 -> program.globals.addAll(statics.properties("", 1..1, program.order()))
            5, 6 -> classes.hierarchy(null)
            else -> holder()
        }
    }

    private fun holder() {
        val name = program.name("Holder")
        lines.block("object $name {") {
            program.globals.addAll(statics.members("$name."))
            repeat(choices.count(0..2)) { functions.write("$name.") }
        }
    }

    private companion object {
        const val MAIN_COST = 6000
    }
}
