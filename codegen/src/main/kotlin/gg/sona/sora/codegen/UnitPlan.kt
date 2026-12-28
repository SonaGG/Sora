package gg.sona.sora.codegen

import gg.sona.sora.mir.MirModule

class UnitPlan internal constructor(
    val module: MirModule,
    val units: List<CodegenUnit>,
    internal val functionNames: Array<ByteArray>,
    internal val globalNames: Array<ByteArray>,
    internal val functionUnits: IntArray?,
    internal val globalUnits: IntArray?,
    private val sharedFunctions: BooleanArray? = null,
    private val sharedGlobals: BooleanArray? = null,
) {
    internal val isSplit: Boolean get() = functionUnits != null

    internal fun sharesFunction(index: Int): Boolean = isSplit && (sharedFunctions == null || sharedFunctions[index])

    internal fun sharesGlobal(index: Int): Boolean = isSplit && (sharedGlobals == null || sharedGlobals[index])

    companion object {
        const val SMALLEST_SPLIT = 24_000L
        const val LARGEST_UNIT = 8_000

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

        fun optimized(module: MirModule, smallestSplit: Long = SMALLEST_SPLIT, largestUnit: Int = LARGEST_UNIT): UnitPlan {
            val weight = module.functions.sumOf { it.heads.size.toLong() }
            return if (weight >= smallestSplit) ReleaseSplitter(module, largestUnit).split() else single(module)
        }
    }
}
