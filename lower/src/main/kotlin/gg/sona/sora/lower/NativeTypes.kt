package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind

internal class NativeTypes(private val program: ProgramLowering) {
    private val module = program.module
    private val types = program.classes.instantiated.mapTo(HashSet()) { it.typeInfo }

    fun addTo(leaks: Leaks) {
        for (info in program.classes.instantiated) if (info.symbol != null || info.layout.elementSize != 0 || info.layout.isForeign) leaks.add(info.typeInfo)
        for (global in module.globals) for (relocation in global.relocations) {
            if (relocation.kind == RelocationKind.FUNCTION_32 || global.isObject && relocation.offset == 0) continue
            if (relocation.target in types) leaks.add(relocation.target) else if (!global.isObject) typeOf(relocation.target)?.let(leaks::add)
        }
        for (function in module.functions) read(function, leaks)
    }

    private fun typeOf(global: Int): Int? =
        module.globals.getOrNull(global)?.takeIf { it.isObject }?.relocations?.firstOrNull { it.offset == 0 }?.target

    private fun read(function: MirFunction, leaks: Leaks) {
        for (instruction in 0..<function.heads.size) if (function.op(instruction) != MirOp.ICMP && !isCreation(function, instruction)) {
            function.forEachOperand(instruction) { if (it >= 0 && function.op(it) == MirOp.GLOBAL_ADDRESS && function.first[it] in types) leaks.add(function.first[it]) }
        }
    }

    private fun isCreation(function: MirFunction, instruction: Int): Boolean {
        val op = function.op(instruction)
        return (op == MirOp.CALL || op == MirOp.INVOKE) && function.first[instruction].let { it == program.runtime.create || it == program.runtime.allocate }
    }
}
