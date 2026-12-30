package gg.sona.sora.lower

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import java.util.BitSet

internal class Constructions(
    private val module: MirModule,
    private val fields: FieldTable,
    private val runtime: RuntimeSymbols,
    private val initialized: Map<Int, Set<Int>>,
    private val selectors: Collection<Selector>,
) {
    private val functions = module.functions
    private val thunks = selectors.mapTo(HashSet()) { it.index }
    private val mutable = BooleanArray(fields.count + 1)
    private val shared = BooleanArray(fields.count + 1)
    private val missing = BooleanArray(fields.count + 1)
    private val exposed = BooleanArray(functions.size)
    private val tracked = arrayOfNulls<BitSet>(functions.size)
    private val summaries = HashMap<Int, ConstructionSummary?>()
    private val origins = HashMap<Int, Int>()
    private var depth = 0

    fun analyze() {
        for ((index, function) in functions.withIndex()) if (!function.isDeclaration) follow(index, function)
        for ((index, function) in functions.withIndex()) scan(index, function)
        for (selector in selectors) selector.targets.values.forEach { exposed[it] = true }
        for ((index, summary) in summaries) if (exposed[index]) summary?.written?.forEach(::change)
    }

    fun stability(field: Int): Int = when {
        field in origins -> stability(origins.getValue(field))
        mutable[field] || !fields.isTracked(field) -> CHANGING
        shared[field] -> INITIALIZED
        else -> CONSTRUCTED
    }

    fun inherit(field: Int, origin: Int) {
        origins[field] = origin
    }

    fun isMissing(field: Int): Boolean = missing[field]

    private fun follow(index: Int, function: MirFunction) {
        val flow by lazy(LazyThreadSafetyMode.NONE) { ControlFlow(function) }
        val globals = initialized[index]
        val written = HashMap<Int, FieldSet>()
        for (instruction in 0..<function.heads.size) {
            when (function.op(instruction)) {
                MirOp.CALL, MirOp.INVOKE -> if (isAllocation(function.first[instruction])) construct(index, flow, instruction)
                MirOp.GLOBAL_ADDRESS -> {
                    val global = function.first[instruction]
                    if (globals == null || global !in globals || function.type(instruction) != MirType.REF) continue
                    val own = initialize(index, flow, instruction)
                    (written[global] ?: FieldSet.EMPTY).and(own).forEach(::change)
                    written[global] = own + (written[global] ?: FieldSet.EMPTY)
                }
                else -> Unit
            }
        }
    }

    private fun isAllocation(callee: Int): Boolean = callee == runtime.create || callee == runtime.allocate

    private fun construct(index: Int, flow: ControlFlow, allocation: Int) {
        val function = flow.function
        val type = function.extra[function.second[allocation]].takeIf { function.op(it) == MirOp.GLOBAL_ADDRESS } ?: return
        val shape = fields.shape(function.first[type]) ?: return
        if (function.op(allocation) == MirOp.INVOKE) return shape.all.forEach { missing[it.number] = true }
        val walk = ConstructionWalk(flow, allocation, isShared = false, LONGEST_WALK, runtime.remember, ::summarize)
        if (walk.run()) track(index, walk)
        val stored = walk.storedOnEscape
        for (slot in shape.all) if (stored != null && slot.number !in stored) missing[slot.number] = true
        observe(walk)
    }

    private fun initialize(index: Int, flow: ControlFlow, address: Int): FieldSet {
        val walk = ConstructionWalk(flow, address, isShared = true, Int.MAX_VALUE, runtime.remember, ::summarize)
        walk.run()
        track(index, walk)
        observe(walk)
        walk.deep.forEach(::change)
        val written = walk.own + walk.direct
        written.forEach { shared[it] = true }
        return written
    }

    private fun observe(walk: ConstructionWalk) {
        walk.early.forEach {
            missing[it] = true
            change(it)
        }
        walk.repeated.forEach(::change)
    }

    private fun track(index: Int, walk: ConstructionWalk) {
        val instructions = tracked[index] ?: BitSet().also { tracked[index] = it }
        for (position in 0..<walk.tracked.size) instructions.set(walk.tracked[position])
    }

    private fun summarize(index: Int): ConstructionSummary? {
        if (index in summaries) return summaries[index]
        val function = functions[index]
        val isFollowed = !function.isDeclaration && index !in thunks && function.parameterTypes.firstOrNull() == MirType.REF
        if (!isFollowed || depth == DEEPEST_CALL) return null
        summaries[index] = null
        depth++
        val walk = ConstructionWalk(ControlFlow(function), 0, isShared = false, Int.MAX_VALUE, runtime.remember, ::summarize)
        walk.run()
        depth--
        track(index, walk)
        return walk.summary.also { summaries[index] = it }
    }

    private fun scan(index: Int, function: MirFunction) {
        if (function.flags and OPEN != 0) exposed[index] = true
        val known = tracked[index]
        for (instruction in 0..<function.heads.size) {
            when (function.op(instruction)) {
                MirOp.STORE -> if (known?.get(instruction) != true) changeAt(function, function.first[instruction])
                MirOp.ATOMIC_EXCHANGE, MirOp.ATOMIC_ADD, MirOp.COMPARE_EXCHANGE -> changeAt(function, function.first[instruction])
                MirOp.CALL, MirOp.INVOKE -> if (known?.get(instruction) != true) exposed[function.first[instruction]] = true
                MirOp.FUNCTION_ADDRESS -> exposed[function.first[instruction]] = true
                else -> Unit
            }
        }
    }

    private fun changeAt(function: MirFunction, address: Int) {
        if (function.op(address) == MirOp.OFFSET) change(function.third[address])
    }

    private fun change(field: Int) {
        mutable[field] = true
    }

    companion object {
        const val CHANGING = 0
        const val CONSTRUCTED = 1
        const val INITIALIZED = 2
        private const val LONGEST_WALK = 4_000
        private const val DEEPEST_CALL = 64
        private val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
    }
}
