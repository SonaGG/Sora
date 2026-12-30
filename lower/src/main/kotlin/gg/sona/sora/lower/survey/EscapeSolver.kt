package gg.sona.sora.lower.survey

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class EscapeSolver(
    private val functions: List<MirFunction>,
    private val targets: CallTargets,
    private val isReached: (Int) -> Boolean,
    private val isAllocator: (Int) -> Boolean,
) {
    private val summaries = arrayOfNulls<EscapeSummary>(functions.size)
    private val callers = HashMap<Int, HashSet<Int>>()
    private val visits = IntArray(functions.size)
    private val pending = ArrayDeque<Int>()
    private val isPending = BooleanArray(functions.size)

    val analyzed: List<Int> get() = functions.indices.filter(::isAnalyzed)

    var exhausted = 0
        private set

    fun solve() {
        order().forEach(::queue)
        while (pending.isNotEmpty()) {
            val index = pending.removeFirst()
            isPending[index] = false
            val summary = if (++visits[index] > MOST_VISITS) EscapeSummary.escaping(functions[index].parameterTypes.size) else summarize(index)
            if (visits[index] == MOST_VISITS + 1) exhausted++
            if (summary.matches(summaries[index])) continue
            summaries[index] = summary
            callers[index]?.forEach(::queue)
        }
    }

    fun isAnalyzed(index: Int): Boolean = index in targets.selectors || !functions[index].isDeclaration && isReached(index)

    fun follow(index: Int, enter: (call: Int, callee: Int, nodes: IntArray) -> Unit): FunctionEscapes {
        val function = functions[index]
        val escapes = FunctionEscapes(function, isAllocator)
        val alternatives = targets.selectors[index]
        if (alternatives != null) {
            val starts = escapes.starts
            for (target in alternatives) enter(NO_CALL, target, call(escapes, target, starts.copyOf(starts.size - 1), starts.last()))
        } else {
            escapes.follow { call, arguments, result ->
                for (target in targets.of(index, function, call)) enter(call, target, call(escapes, target, arguments, result))
            }
        }
        return escapes
    }

    private fun call(escapes: FunctionEscapes, callee: Int, arguments: IntArray, result: Int): IntArray {
        if (isAnalyzed(callee)) return (summaries[callee] ?: EscapeSummary.empty(arguments.size)).apply(escapes.graph, arguments, result)
        RuntimeEffects.apply(escapes.graph, functions[callee].name, arguments, result)
        return NO_NODES
    }

    private fun summarize(index: Int): EscapeSummary {
        val escapes = follow(index) { _, _, _ -> }
        return SummaryBuilder(escapes.graph).build(escapes.starts)
    }

    private fun queue(index: Int) {
        if (isPending[index]) return
        isPending[index] = true
        pending.addLast(index)
    }

    private fun order(): List<Int> {
        val result = ArrayList<Int>()
        val isSeen = BooleanArray(functions.size)
        val stack = ArrayDeque<Pair<Int, Iterator<Int>>>()
        for (root in analyzed) {
            if (isSeen[root]) continue
            isSeen[root] = true
            stack.addLast(root to calleesOf(root).iterator())
            while (stack.isNotEmpty()) {
                val (index, callees) = stack.last()
                if (!callees.hasNext()) {
                    result.add(index)
                    stack.removeLast()
                    continue
                }
                val callee = callees.next()
                callers.getOrPut(callee, ::HashSet).add(index)
                if (isSeen[callee]) continue
                isSeen[callee] = true
                stack.addLast(callee to calleesOf(callee).iterator())
            }
        }
        return result
    }

    private fun calleesOf(index: Int): Set<Int> {
        targets.selectors[index]?.let { return it.toSet() }
        val function = functions[index]
        val result = LinkedHashSet<Int>()
        for (instruction in 0..<function.heads.size) {
            val op = function.op(instruction)
            if (op == MirOp.CALL || op == MirOp.INVOKE) targets.of(index, function, instruction).filterTo(result, ::isAnalyzed)
        }
        return result
    }

    companion object {
        const val NO_CALL = -1
        private const val MOST_VISITS = 40
        private val NO_NODES = IntArray(0)
    }
}
