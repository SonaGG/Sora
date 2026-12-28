package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirType
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ProgramPartitionTest {
    @Test
    fun packedUnitsKeepTheOrderAndTheLimit() {
        val groups = groups()
        val units = GroupPacking(LIMIT).pack(groups)
        assertEquals(groups, units.flatten())
        assertTrue(units.all { unit -> unit.sumOf(UnitGroup::weight) <= LIMIT })
        assertTrue(units.size <= 4 * groups.sumOf(UnitGroup::weight) / LIMIT, "${units.size}")
    }

    @Test
    fun smallEditsMoveNoOtherGroup() {
        val groups = groups()
        val before = GroupPacking(LIMIT).pack(groups).map(::keys).toSet()
        val changes = groups.indices.map { edited ->
            val grown = groups.mapIndexed { index, group -> if (index == edited) group(index, group.weight + 5) else group }
            GroupPacking(LIMIT).pack(grown).map(::keys).count { it !in before }
        }
        assertTrue(changes.count { it == 0 } >= groups.size * 9 / 10, "$changes")
    }

    @Test
    fun largeFilesAreDivided() {
        val before = files(edited = null)
        assertTrue(before.size > 2, "${before.keys}")
        val after = files(edited = "large/Large.f07")
        assertEquals(before.keys, after.keys)
        assertEquals(1, before.keys.count { before[it] != after[it] })
    }

    private fun files(edited: String?): Map<String, List<Int>> {
        val module = MirModule("sample")
        for (index in 0..<20) define(module, "large/Large.f%02d".format(index), "app/large/Large.kt", 2000, edited)
        define(module, "small/small", "app/small/Small.kt", 100, edited)
        val plan = UnitPlan.optimized(module, 0)
        return plan.units.associate { unit -> unit.name to unit.functions.map { module.functions[it].heads.size } }
    }

    private fun define(module: MirModule, name: String, origin: String, size: Int, edited: String?) {
        val function = MirFunction(name, MirType.I64, emptyList(), FunctionFlag.MANAGED.mask)
        function.origin = origin
        module.add(function)
        val builder = MirBuilder(function)
        builder.startBlock()
        repeat(if (name == edited) size + 10 else size) { builder.const(MirType.I64, it.toLong()) }
        builder.ret(builder.const(MirType.I64, 0))
    }

    private fun keys(unit: List<UnitGroup>): List<String> = unit.map(UnitGroup::key)

    private fun groups(): List<UnitGroup> = List(COUNT) { group(it, 20 + it * 37 % 90) }

    private fun group(index: Int, weight: Int) = UnitGroup("app/File%03d.kt".format(index), IntBuffer(), weight)

    private companion object {
        const val COUNT = 300
        const val LIMIT = 1000
    }
}
