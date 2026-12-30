package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind

internal class AbandonedFunctions(private val module: MirModule, private val selectors: Collection<Selector>, private val isKept: (Int) -> Boolean) {
    private val used = BooleanArray(module.functions.size)
    private val pending = ArrayDeque<Int>()

    fun empty() {
        module.functions.forEachIndexed { index, function -> if (function.flags and OPEN != 0) use(index) }
        for (selector in selectors) {
            use(selector.index)
            selector.targets.values.forEach(::use)
        }
        for (global in module.globals) for (relocation in global.relocations) if (relocation.kind == RelocationKind.FUNCTION_32) use(relocation.target)
        while (pending.isNotEmpty()) follow(pending.removeFirst())
        module.functions.toList().forEachIndexed { index, function -> if (!used[index] && !isKept(index) && !function.isDeclaration) module.replace(index, function.emptied()) }
    }

    private fun follow(index: Int) {
        val function = module.functions[index]
        for (instruction in 0..<function.heads.size) {
            val op = function.op(instruction)
            if (op == MirOp.CALL || op == MirOp.INVOKE || op == MirOp.FUNCTION_ADDRESS) use(function.first[instruction])
        }
    }

    private fun use(function: Int) {
        if (used[function]) return
        used[function] = true
        pending.addLast(function)
    }

    private companion object {
        val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
    }
}
