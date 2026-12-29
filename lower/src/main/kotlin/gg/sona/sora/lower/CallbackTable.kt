package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.ParameterCopy

internal class CallbackTable(private val program: ProgramLowering) {
    private val callbacks = HashMap<Declaration, Int>()

    fun of(target: Declaration): Int = callbacks.getOrPut(target) { create(target, "callback:${callbacks.size}:${target.name}") }

    fun export(target: Declaration, name: String) {
        create(target, name)
    }

    private fun create(target: Declaration, name: String): Int {
        val types = program.foreignTypes.of(target)
        return define(name, types, target.scope) { thunks.callback(target, program.signature(target), types, it) }
    }

    fun define(name: String, types: ForeignSignature, scope: Scope, body: FunctionLowering.(ForeignPassing) -> Unit): Int {
        val passing = program.abi.convention.passing(types.parameters, types.result)
        val function = MirFunction(name, returned(passing, types.result), passing.parameterTypes(), FLAGS, copies(passing, types))
        return program.lowered(function, scope) { body(passing) }
    }

    private fun marksTarget(passing: ForeignPassing): Boolean = passing.hasTarget && program.abi.convention.marksTarget

    private fun copies(passing: ForeignPassing, types: ForeignSignature): List<ParameterCopy> {
        val copies = passing.copies(types.parameters)
        if (!marksTarget(passing)) return copies
        return copies + ParameterCopy(0, Math.toIntExact(checkNotNull(types.result.layout).size), ParameterCopy.RESULT_TARGET)
    }

    private fun returned(passing: ForeignPassing, result: ForeignType): MirType {
        if (marksTarget(passing)) return MirType.VOID
        val type = passing.result.returned
        val isNarrow = result.layout == null && (type == MirType.I8 || type == MirType.I16)
        return if (isNarrow && program.abi.convention.extendsIntegers) MirType.I32 else type
    }

    private companion object {
        val FLAGS = FunctionFlag.MANAGED.mask or FunctionFlag.EXPORTED.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.CALLBACK.mask
    }
}
