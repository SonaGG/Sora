package gg.sona.sora.lower

internal class ExternalTable(private val program: ProgramLowering) {
    private val declared = HashMap<String, Int>()

    fun of(name: String, signature: Signature): Int = declared.getOrPut(name) {
        require(name)
        program.declare(name, signature, RuntimeFunctions.flags(name))
    }

    fun require(name: String) {
        program.objective.use(name, isDeclared = false)
        for (symbol in RuntimeRequirements.of(name)) {
            val type = ArrayType.entries.firstOrNull { it.symbol == symbol }
            if (type != null) program.classes.array(type).symbol = symbol
            else if (symbol == WEAK_REFERENCE_TYPE) program.classes.of(program.resolver.classNamed("kotlin.native.ref", "RegularWeakReferenceImpl")).symbol = symbol
            else if (!program.runtimeCalls.export(symbol) && symbol != STRING_TYPE) program.throwers.export(symbol)
        }
    }

    private companion object {
        const val STRING_TYPE = "sora_string_type"
        const val WEAK_REFERENCE_TYPE = "sora_weak_reference_type"
    }
}
