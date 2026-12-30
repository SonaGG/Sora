package gg.sona.sora.lower.survey

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class Placements(private val functions: List<MirFunction>, private val solver: EscapeSolver, private val isAllocator: (Int) -> Boolean) {
    private val outcomes = HashMap<Long, Int>()
    private val edges = HashMap<Long, LongLinks>()
    private val pending = ArrayDeque<Long>()
    private val sites = HashMap<Long, SiteOrigin>()

    fun run(isOpen: (Int) -> Boolean) {
        for (index in solver.analyzed) follow(index)
        for ((site, origin) in sites) if (origin.node != EscapeSummary.NONE) link(key(index(site), origin.node), site, origin.isCarried) else mark(site, origin.outcome)
        for (index in solver.analyzed) if (isOpen(index)) repeat(LARGEST_SUMMARY) { mark(key(index, it), Placement.ESCAPING) }
        while (pending.isNotEmpty()) spread(pending.removeFirst())
    }

    fun of(function: Int, instruction: Int): Placement? {
        val origin = sites[siteKey(function, instruction)] ?: return null
        return Placement(origin.node == EscapeSummary.NONE && origin.outcome != Placement.ESCAPING, origin.isReturned, origin.isCarried, outcomes[siteKey(function, instruction)] ?: 0)
    }

    private fun follow(index: Int) {
        val function = functions[index]
        val entries = ArrayList<Triple<Int, Int, IntArray>>()
        val escapes = solver.follow(index) { call, callee, nodes -> if (nodes.size > 1) entries.add(Triple(call, callee, nodes)) }
        val summary = SummaryBuilder(escapes.graph)
        val result = summary.build(escapes.starts).result
        val loops = LoopCarry(function, escapes)
        for ((call, callee, nodes) in entries) for (node in 1..<nodes.size) {
            val target = key(callee, node)
            if (escapes.graph.escapes(nodes[node])) mark(target, Placement.ESCAPING)
            else {
                val isCarried = call != EscapeSolver.NO_CALL && loops.isCarried(call, nodes[node])
                val own = summary.numberOf(nodes[node])
                if (own == EscapeSummary.NONE) mark(target, if (isCarried) Placement.ACCUMULATING else Placement.BOUNDED) else link(key(index, own), target, isCarried)
            }
        }
        if (escapes.starts.isEmpty()) return
        for (instruction in 0..<function.heads.size) {
            val op = function.op(instruction)
            if (op != MirOp.CALL && op != MirOp.INVOKE || !isAllocator(function.first[instruction])) continue
            sites[siteKey(index, instruction)] = originOf(escapes, summary, loops, result, instruction)
        }
    }

    private fun originOf(escapes: FunctionEscapes, summary: SummaryBuilder, loops: LoopCarry, result: Int, instruction: Int): SiteOrigin {
        val node = escapes.nodeOf(instruction)
        if (escapes.graph.escapes(node)) return SiteOrigin(EscapeSummary.NONE, Placement.ESCAPING, isCarried = false, isReturned = false)
        val isCarried = loops.isCarried(instruction, node)
        val own = summary.numberOf(node)
        val outcome = if (isCarried) Placement.ACCUMULATING else Placement.BOUNDED
        return SiteOrigin(own, outcome, isCarried, own != EscapeSummary.NONE && own == result)
    }

    private fun mark(key: Long, bits: Int) {
        val old = outcomes[key] ?: 0
        if (old or bits == old) return
        outcomes[key] = old or bits
        pending.addLast(key)
    }

    private fun link(source: Long, target: Long, isCarried: Boolean) {
        edges.getOrPut(source, ::LongLinks).add(target, isCarried)
    }

    private fun spread(key: Long) {
        val bits = outcomes[key] ?: return
        edges[key]?.forEach { target, isCarried ->
            mark(target, if (isCarried && bits and Placement.BOUNDED != 0) bits and Placement.BOUNDED.inv() or Placement.ACCUMULATING else bits)
        }
    }

    private fun key(function: Int, node: Int): Long = function.toLong() shl Int.SIZE_BITS or node.toLong()

    private fun siteKey(function: Int, instruction: Int): Long = key(function, instruction) or SITE

    private fun index(site: Long): Int = (site and SITE.inv() ushr Int.SIZE_BITS).toInt()

    private companion object {
        const val SITE = 1L shl 62
        const val LARGEST_SUMMARY = 100
    }
}
