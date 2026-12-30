package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp

internal class UnitImports(private val module: MirModule, private val partition: ProgramPartition, private val calls: CallGraph) {
    val copies = IntBuffer()
    val bodies = IntBuffer()
    val data = IntBuffer()
    private val limits = HashMap<Int, Int>()
    private val seenData = HashSet<Int>()

    fun collect(unit: Int, functions: IntArray) {
        functions.forEach { visit(it, unit, LARGEST_IMPORT) }
        val pending = ArrayDeque(limits.keys.sorted())
        val visited = HashMap<Int, Int>()
        while (pending.isNotEmpty()) {
            val function = pending.removeFirst()
            val limit = limits.getValue(function)
            if (visited.getOrDefault(function, 0) >= limit) continue
            visited[function] = limit
            visit(function, unit, limit * DECAY_NUMERATOR / DECAY_DENOMINATOR, pending::add)
        }
        for (function in limits.keys.sorted()) (if (isCopied(function)) copies else bodies).add(function)
        seenData.sorted().forEach(data::add)
    }

    private fun visit(index: Int, unit: Int, limit: Int, found: (Int) -> Unit = {}) {
        val function = module.functions[index]
        for (instruction in 0..<function.heads.size) {
            val target = function.first[instruction]
            when (function.op(instruction)) {
                MirOp.CALL, MirOp.INVOKE -> if (isImported(target, unit, limit) && limits.getOrDefault(target, 0) < limit) {
                    limits[target] = limit
                    found(target)
                }
                MirOp.GLOBAL_ADDRESS -> if (partition.globalUnits[target] != unit && isReadable(target)) seenData.add(target)
                else -> Unit
            }
        }
    }

    private fun isImported(index: Int, unit: Int, limit: Int): Boolean {
        val function = module.functions[index]
        if (function.isDeclaration || partition.functionUnits[index] == unit) return false
        if (function.flags and FORBIDDEN != 0 || calls.callsForeignCode[index]) return false
        return function.heads.size <= when {
            function.isForced -> LARGEST_FORCED
            function.flags and FunctionFlag.CONSTRUCTOR.mask != 0 -> maxOf(limit, LARGEST_CONSTRUCTOR)
            else -> maxOf(limit, LARGEST_COPY)
        }
    }

    private fun isCopied(index: Int): Boolean {
        val function = module.functions[index]
        if (calls.isAddressTaken[index] || function.flags and FunctionFlag.EXPORTED.mask != 0) return false
        return function.isForced || function.heads.size <= LARGEST_COPY
    }

    private fun isReadable(index: Int): Boolean {
        val global = module.globals[index]
        return global.isConstant && global.bytes.size <= LARGEST_DATA
    }

    private companion object {
        const val LARGEST_IMPORT = 80
        const val LARGEST_COPY = 24
        const val LARGEST_CONSTRUCTOR = 100
        const val LARGEST_FORCED = 2_000
        const val LARGEST_DATA = 1_024
        const val DECAY_NUMERATOR = 7
        const val DECAY_DENOMINATOR = 10
        val FORBIDDEN = FunctionFlag.NO_INLINE.mask or FunctionFlag.COLD.mask or FunctionFlag.NO_RETURN.mask or FunctionFlag.FOREIGN.mask
    }
}
