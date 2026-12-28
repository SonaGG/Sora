package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.RelocationKind
import java.util.TreeMap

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
        val files = groups.keys.sorted().flatMap { divided(UnitGroup(it, groups.getValue(it), weight(groups.getValue(it)))) }
        val (foreign, others) = files.partition { it.key == FOREIGN }
        for (unit in GroupPacking(LARGEST_UNIT).pack(others) + foreign.map(::listOf)) {
            keys.add(unit.first().key)
            for (group in unit) for (position in 0..<group.members.size) functionUnits[group.members[position]] = keys.lastIndex
        }
    }

    private fun divided(group: UnitGroup): List<UnitGroup> {
        if (group.weight <= LARGEST_UNIT || group.key == FOREIGN) return listOf(group)
        val parts = TreeMap<String, IntBuffer>()
        for (position in 0..<group.members.size) {
            val function = group.members[position]
            parts.getOrPut(module.functions[function].name) { IntBuffer() }.add(function)
        }
        return parts.map { (name, members) -> UnitGroup("${group.key}:$name", members, weight(members)) }
    }

    private fun weight(members: IntBuffer): Int {
        var weight = 0
        for (position in 0..<members.size) weight += module.functions[members[position]].heads.size
        return weight
    }

    private fun home(function: Int): String {
        if (calls.callsForeignCode[function]) return FOREIGN
        val body = module.functions[function]
        val caller = calls.firstCallers[function]
        val follows = calls.isCalledOnce(function) && body.heads.size <= LARGEST_PRIVATE && caller != CallGraph.NONE
        val owner = if (follows && !calls.callsForeignCode[caller]) module.functions[caller].origin else null
        return owner ?: body.origin ?: shared(function)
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
        if (NONE !in globalUnits) return
        keys.add(DATA)
        for (index in globalUnits.indices) if (globalUnits[index] == NONE) globalUnits[index] = keys.lastIndex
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
        private const val DATA = "~static"
        private const val SHARED = "~shared:"
        private const val SHARED_BUCKETS = 8
        private const val LARGEST_UNIT = 12_000
        private const val LARGEST_PRIVATE = 200
    }
}
