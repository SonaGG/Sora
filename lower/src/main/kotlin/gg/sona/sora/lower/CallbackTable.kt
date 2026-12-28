package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag

internal class CallbackTable(private val program: ProgramLowering) {
    private val callbacks = HashMap<Declaration, Int>()

    fun of(target: Declaration): Int = callbacks.getOrPut(target) {
        val signature = program.signature(target)
        (signature.parameters + signature.result).forEach(ForeignValues::checked)
        val name = "callback:${callbacks.size}:${target.name}"
        program.lowered(name, ForeignValues.stored(signature), target.scope, FLAGS) { thunks.callback(target, signature) }
    }

    private companion object {
        val FLAGS = FunctionFlag.MANAGED.mask or FunctionFlag.EXPORTED.mask or FunctionFlag.NO_INLINE.mask
    }
}
