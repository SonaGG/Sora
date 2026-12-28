package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag

internal class CallbackTable(private val program: ProgramLowering) {
    private val callbacks = HashMap<Declaration, Int>()

    fun of(target: Declaration): Int = callbacks.getOrPut(target) {
        val types = program.foreignTypes.of(target)
        val name = "callback:${callbacks.size}:${target.name}"
        program.lowered(name, types.carried, target.scope, FLAGS) { thunks.callback(target, program.signature(target), types) }
    }

    private companion object {
        val FLAGS = FunctionFlag.MANAGED.mask or FunctionFlag.EXPORTED.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.CALLBACK.mask
    }
}
