package gg.sona.sora.codegen

import gg.sona.sora.mir.MirModule

class UnitPlan internal constructor(
    val module: MirModule,
    val units: List<CodegenUnit>,
    internal val functionNames: Array<ByteArray>,
    internal val globalNames: Array<ByteArray>,
    internal val functionUnits: IntArray?,
    internal val globalUnits: IntArray?,
) {
    internal val isSplit: Boolean get() = functionUnits != null

    companion object {
        fun single(module: MirModule): UnitPlan {
            val functions = module.functions
            val globals = module.globals
            val weight = functions.sumOf { it.heads.size.toLong() }
            val unit = CodegenUnit(module.name, IntArray(functions.size) { it }, IntArray(globals.size) { it }, weight, usesForeignCode = true)
            return UnitPlan(
                module,
                listOf(unit),
                Array(functions.size) { functions[it].name.encodeToByteArray() },
                Array(globals.size) { globals[it].name.encodeToByteArray() },
                functionUnits = null,
                globalUnits = null,
            )
        }

        fun split(module: MirModule): UnitPlan = UnitSplitter(module).split()
    }
}
