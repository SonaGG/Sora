package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind

internal class CallGraph(private val module: MirModule) {
    val firstCallers = IntArray(module.functions.size) { NONE }
    val isAddressTaken = BooleanArray(module.functions.size)
    val callsForeignCode = BooleanArray(module.functions.size)
    private val callCounts = IntArray(module.functions.size)

    init {
        module.functions.indices.forEach(::visit)
        for (global in module.globals) {
            for (relocation in global.relocations) if (relocation.kind == RelocationKind.FUNCTION_32) isAddressTaken[relocation.target] = true
        }
    }

    fun isCalledOnce(function: Int): Boolean = callCounts[function] == 1 && !isAddressTaken[function]

    private fun visit(caller: Int) {
        val function = module.functions[caller]
        for (index in 0..<function.heads.size) {
            val op = function.op(index)
            if (op != MirOp.CALL && op != MirOp.INVOKE && op != MirOp.FUNCTION_ADDRESS) continue
            val callee = function.first[index]
            if (module.functions[callee].flags and FunctionFlag.FOREIGN.mask != 0) callsForeignCode[caller] = true
            if (op == MirOp.FUNCTION_ADDRESS) isAddressTaken[callee] = true else callCounts[callee]++
            if (firstCallers[callee] == NONE && callee != caller) firstCallers[callee] = caller
        }
    }

    companion object {
        const val NONE = -1
    }
}
