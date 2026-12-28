package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind

internal class ProgramPartition(private val module: MirModule, private val names: LinkNames, private val calls: CallGraph) {
    val keys = ArrayList<String>()
    val functionUnits = IntArray(module.functions.size) { NONE }
    val globalUnits = IntArray(module.globals.size) { NONE }

    init {
        placeFunctions()
        placeGlobals()
    }

    private fun placeFunctions() {
        val groups = HashMap<String, IntBuffer>()
        module.functions.forEachIndexed { index, function ->
            if (!function.isDeclaration) groups.getOrPut(home(index)) { IntBuffer() }.add(index)
        }
        var weight = 0
        for (key in groups.keys.sorted()) {
            val members = groups.getValue(key)
            if (keys.isEmpty() || key == FOREIGN || keys.last() == FOREIGN || isBoundary(key, weight)) {
                keys.add(key)
                weight = 0
            }
            for (position in 0..<members.size) {
                functionUnits[members[position]] = keys.lastIndex
                weight += module.functions[members[position]].heads.size
            }
        }
    }

    private fun isBoundary(key: String, weight: Int): Boolean =
        weight >= LARGEST_UNIT || weight >= SMALLEST_UNIT && StableHash.bucket(key, BOUNDARY_ODDS) == 0

    private fun home(function: Int): String {
        var current = function
        repeat(LONGEST_CHAIN) {
            val body = module.functions[current]
            val caller = calls.firstCallers[current]
            val follows = body.origin == null || calls.isCalledOnce(current) && body.heads.size <= LARGEST_PRIVATE
            if (calls.callsForeignCode[current]) return FOREIGN
            if (!follows || caller == CallGraph.NONE) return body.origin ?: shared(current)
            current = caller
        }
        return module.functions[current].origin ?: shared(current)
    }

    private fun shared(function: Int): String = "$SHARED${StableHash.bucket(names.functions[function], SHARED_BUCKETS)}"

    private fun placeGlobals() {
        val pending = IntBuffer()
        for (unit in keys.indices) {
            for (index in functionUnits.indices) if (functionUnits[index] == unit) claimGlobals(index, unit, pending)
        }
        var next = 0
        while (next < pending.size) {
            val global = pending[next++]
            for (relocation in module.globals[global].relocations) {
                if (relocation.kind != RelocationKind.FUNCTION_32) claim(relocation.target, globalUnits[global], pending)
            }
        }
        for (index in globalUnits.indices) if (globalUnits[index] == NONE) globalUnits[index] = 0
    }

    private fun claimGlobals(index: Int, unit: Int, pending: IntBuffer) {
        val function = module.functions[index]
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) == MirOp.GLOBAL_ADDRESS) claim(function.first[instruction], unit, pending)
        }
    }

    private fun claim(global: Int, unit: Int, pending: IntBuffer) {
        if (globalUnits[global] != NONE) return
        globalUnits[global] = unit
        pending.add(global)
    }

    companion object {
        const val NONE = -1
        const val FOREIGN = "~foreign"
        private const val SHARED = "~shared:"
        private const val SHARED_BUCKETS = 8
        private const val SMALLEST_UNIT = 6_000
        private const val LARGEST_UNIT = 12_000
        private const val BOUNDARY_ODDS = 4
        private const val LARGEST_PRIVATE = 200
        private const val LONGEST_CHAIN = 8
    }
}
