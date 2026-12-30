package gg.sona.sora.lower.survey

import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.MirFunction

internal class CallTargets(private val values: ValueFlow, private val dispatches: Map<Int, Map<Int, Int>>) {
    private val all by lazy(LazyThreadSafetyMode.NONE) { dispatches.mapValues { (_, targets) -> targets.values.filter(values::isReached).distinct().toIntArray() } }

    val selectors: Map<Int, IntArray> get() = all

    fun of(index: Int, function: MirFunction, call: Int): IntArray {
        val callee = function.first[call]
        val targets = dispatches[callee] ?: return intArrayOf(callee)
        val types = values.types(index, function.extra[function.second[call]])
        if (types.isUnknown) return intArrayOf(callee)
        val reached = types.toList().mapNotNull(targets::get).distinct()
        return if (reached.size > LARGEST) intArrayOf(callee) else reached.toIntArray()
    }

    private companion object {
        const val LARGEST = 8
    }
}
