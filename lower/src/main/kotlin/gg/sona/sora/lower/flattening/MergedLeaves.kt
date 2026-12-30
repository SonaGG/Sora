package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.Representation
import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.FunctionCloner
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction

internal class MergedLeaves(private val source: MirFunction, private val builder: MirBuilder) {
    private val contents = LinkedHashMap<Int, FlatContent>()
    private val created = HashMap<Int, IntArray>()
    private val entries = HashMap<Int, ArrayList<IntArray>>()
    private val supplied = HashMap<Pair<Int, Int>, IntArray>()

    fun contentOf(phi: Int): FlatContent? = contents[phi]

    fun expect(phi: Int, content: FlatContent) {
        contents[phi] = content
        repeat(source.second[phi]) { entries.getOrPut(blockOf(phi, it), ::ArrayList).add(intArrayOf(phi, it)) }
    }

    fun create(phi: Int, leaves: List<Representation>): IntArray =
        IntArray(leaves.size) { builder.phi(leaves[it].type, source.second[phi]) }.also { created[phi] = it }

    fun supply(block: Int, leavesOf: (phi: Int, value: Int) -> IntArray) {
        for ((phi, entry) in entries[block].orEmpty()) supplied[phi to entry] = leavesOf(phi, source.extra[source.first[phi] + entry * 2 + 1])
    }

    fun complete(cloner: FunctionCloner) {
        for ((phi, copies) in created) {
            var count = 0
            repeat(source.second[phi]) { entry ->
                val block = cloner.exit(blockOf(phi, entry))
                if (block == ControlFlow.NO_BLOCK) return@repeat
                val values = supplied.getValue(phi to entry)
                copies.forEachIndexed { index, copy -> builder.setIncoming(copy, count, block, values[index]) }
                count++
            }
            for (copy in copies) builder.limitIncoming(copy, count)
        }
    }

    private fun blockOf(phi: Int, entry: Int): Int = source.extra[source.first[phi] + entry * 2]
}
