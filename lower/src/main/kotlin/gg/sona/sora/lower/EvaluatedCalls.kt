package gg.sona.sora.lower

internal class EvaluatedCalls(private val program: ProgramLowering, private val memory: EvaluatedMemory, private val flags: Map<Int, Int>, private val isDone: (Int) -> Boolean) {
    private val runtime = program.runtime
    private val functions = program.module.functions
    private val allocators = ArrayType.entries.mapNotNull { type -> program.arrays.allocatorOf(type)?.let { it to type } }.toMap()
    private val running = ArrayList<Int>()
    private val created = HashMap<Int, ArrayList<EvaluatedObject>>()
    val finished = LinkedHashSet<Int>()

    val current: Int get() = running.lastOrNull() ?: throw EvaluationFailure("runs outside an initializer")

    fun state(address: EvaluatedValue): EvaluatedValue? {
        val initializer = flags[address.target?.global] ?: return null
        return EvaluatedValue.of(isDone(initializer) || initializer in finished)
    }

    fun builtIn(callee: Int, arguments: List<EvaluatedValue>): EvaluatedValue? {
        allocators[callee]?.let { return EvaluatedValue(0, record(memory.createArray(it, arguments[0].bits, current))) }
        if (callee == runtime.create) return EvaluatedValue(0, record(memory.create(typeOf(arguments[0]), current)))
        if (!functions[callee].isDeclaration) return null
        return when (val name = functions[callee].name) {
            "sora_allocate" -> {
                if (arguments[1].bits != 0L) throw EvaluationFailure("creates an array")
                EvaluatedValue(0, record(memory.create(typeOf(arguments[0]), current)))
            }
            "sora_remember", "sora_remember_element", "sora.hold" -> EvaluatedValue.ZERO
            "Kotlin_Int_countLeadingZeroBits" -> EvaluatedValue(arguments[0].bits.toInt().countLeadingZeroBits().toLong())
            "sora_begin_initialization" -> begin(arguments[0])
            "sora_end_initialization" -> end(arguments[0], arguments[1])
            else -> throw EvaluationFailure("calls $name")
        }
    }

    private fun typeOf(argument: EvaluatedValue): Int = argument.target?.global ?: throw EvaluationFailure("creates an unknown type")

    private fun record(value: EvaluatedObject): EvaluatedObject = value.also { created.getOrPut(current) { ArrayList() }.add(it) }

    private fun begin(flag: EvaluatedValue): EvaluatedValue {
        val initializer = flags[flag.target?.global] ?: throw EvaluationFailure("starts an unknown initializer")
        if (initializer == running.lastOrNull()) return EvaluatedValue.ONE
        if (initializer in running || initializer in finished) throw EvaluationFailure("initializes in a cycle")
        running.add(initializer)
        return EvaluatedValue.ZERO
    }

    private fun end(flag: EvaluatedValue, state: EvaluatedValue): EvaluatedValue {
        if (flags[flag.target?.global] != current || state.bits != 1L) throw EvaluationFailure("fails")
        memory.seal(current, created.remove(current).orEmpty())
        finished.add(running.removeLast())
        return EvaluatedValue.ZERO
    }
}
