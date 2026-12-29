package gg.sona.sora.mir

class ParameterTable(private val module: MirModule) {
    private val parameters = arrayOfNulls<Array<Parameter?>>(module.functions.size)

    val sites = ArrayList<ArgumentSite>()

    val all: List<Parameter> get() = parameters.filterNotNull().flatMap { it.filterNotNull() }

    init {
        val taken = addressesTaken()
        module.functions.forEachIndexed { index, function -> if (isChangeable(function) && !taken[index]) add(index, function) }
    }

    operator fun get(function: Int, position: Int): Parameter? = parameters[function]?.get(position)

    fun isChanged(function: Int): Boolean = parameters[function]?.any { it != null && it.isPromoted } == true

    private fun add(index: Int, function: MirFunction) {
        if (MirType.REF !in function.parameterTypes) return
        parameters[index] = Array(function.parameterTypes.size) { if (function.parameterTypes[it] == MirType.REF) Parameter(index, it) else null }
    }

    private fun isChangeable(function: MirFunction): Boolean =
        !function.isDeclaration && function.flags and FunctionFlag.MANAGED.mask != 0 && function.flags and FIXED == 0 && function.copies.isEmpty()

    private fun addressesTaken(): BooleanArray {
        val taken = BooleanArray(module.functions.size)
        for (function in module.functions) {
            for (instruction in 0..<function.heads.size) if (function.op(instruction) == MirOp.FUNCTION_ADDRESS) taken[function.first[instruction]] = true
        }
        for (global in module.globals) {
            for (relocation in global.relocations) if (relocation.kind == RelocationKind.FUNCTION_32) taken[relocation.target] = true
        }
        return taken
    }

    private companion object {
        val FIXED = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask or FunctionFlag.FOREIGN.mask or FunctionFlag.CONTEXT.mask or
            FunctionFlag.SHARED.mask or FunctionFlag.BACKWARD.mask
    }
}
