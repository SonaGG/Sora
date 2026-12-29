package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class Specialization(private val program: ProgramLowering, constructions: Constructions) {
    private val module = program.module
    private val targets = program.dispatch.all.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val known = KnownObjects(program, constructions, targets)
    private val parameters = DispatchedParameters(module, targets)
    private val loops = LoopDistance(module, targets)
    private val copies = LinkedHashMap<Frame, Int>()
    private val pending = ArrayDeque<Pair<Frame, Int>>()
    private val hot = HashSet<Int>()
    private val string = program.classes.string.typeInfo
    private val closures = program.dispatch.all.flatMapTo(HashSet()) { selector -> selector.targets.keys.filter { it.closure != null }.map { it.typeInfo } }
    private val redirects = IntBuffer()
    private var budget = maxOf(SMALLEST_BUDGET, module.functions.sumOf { it.heads.size } / BUDGET_SHARE)

    fun run() {
        for (index in module.functions.indices) if (!module.functions[index].isDeclaration && index !in targets) rewrite(Frame(index, emptyList()), index)
        while (pending.isNotEmpty()) pending.removeFirst().let { (frame, copy) -> rewrite(frame, copy) }
        for (index in 0..<redirects.size step 3) module.functions[redirects[index]].redirect(redirects[index + 1], redirects[index + 2])
    }

    private fun rewrite(frame: Frame, target: Int) {
        val source = module.functions[frame.function]
        val ranges by lazy(LazyThreadSafetyMode.NONE) { LoopRanges(source) }
        val isHot = target in hot
        for (instruction in 0..<source.heads.size) {
            val op = source.op(instruction)
            if (op != MirOp.CALL && op != MirOp.INVOKE) continue
            val arguments = known.arguments(frame, source, instruction)
            val callee = source.first[instruction]
            val direct = if (callee in targets) known.target(callee, arguments.firstOrNull()) ?: continue else callee
            val chosen = specialize(direct, arguments, module.functions[target], isHot || instruction in ranges)
            if (chosen == callee) continue
            redirects.add(target)
            redirects.add(instruction)
            redirects.add(chosen)
        }
    }

    private fun specialize(callee: Int, arguments: List<KnownObject?>, caller: MirFunction, isRepeated: Boolean): Int {
        val function = module.functions[callee]
        if (function.isDeclaration || function.flags and FIXED != 0 || callee in program.initialized) return callee
        val size = function.heads.size
        val useful = arguments.mapIndexed { index, value -> value?.takeIf { parameters.isDispatched(callee, index) && (it.type != string || size <= SMALL) } }
        if (useful.all { it == null }) return callee
        if (size > SMALL && useful.none { it != null && holdsClosure(it) }) return callee
        val isTiny = size <= TINY && loops.isNear(callee) && useful.none { it?.type == string }
        if (!isTiny && useful.indices.none { useful[it] != null && (isRepeated || parameters.isRepeated(callee, it)) }) return callee
        val frame = Frame(callee, useful)
        copies[frame]?.let { return it }
        if (size > minOf(budget, LARGEST)) return callee
        budget -= size
        val index = module.add(function.duplicate())
        program.identify(index, function.identity, function.origin, frame.arguments.map(::describe))
        module.functions[index].origin = caller.origin ?: function.origin
        program.scopes[callee]?.let { program.scopes[index] = it }
        if (isRepeated) hot.add(index)
        copies[frame] = index
        pending.addLast(frame to index)
        return index
    }

    private fun holdsClosure(value: KnownObject): Boolean = value.type in closures || value.fields.values.any(::holdsClosure)

    private fun describe(value: KnownObject?): String {
        if (value == null) return ""
        val slots = program.fields.shape(value.type)?.all.orEmpty()
        val content = slots.withIndex().joinToString { (index, slot) -> value.fields[slot.number]?.let { "$index:${describe(it)}" }.orEmpty() }
        return "${module.globals[value.type].name}{$content}"
    }

    private companion object {
        const val BUDGET_SHARE = 5
        const val SMALLEST_BUDGET = 20_000
        const val TINY = 24
        const val SMALL = 48
        const val LARGEST = 1_500
        val FIXED = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.COLD.mask
    }
}
