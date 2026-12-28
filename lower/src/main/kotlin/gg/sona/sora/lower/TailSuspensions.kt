package gg.sona.sora.lower

import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.MirOp

internal class TailSuspensions(private val flow: ControlFlow, private val unitObject: Int) {
    private val body = flow.function

    fun isTail(block: Int): Boolean {
        val resume = flow.start(block)
        val branch = flow.terminator(block)
        if (body.op(branch) != MirOp.COND_BR || body.op(body.first[branch]) != MirOp.RESUMED) return false
        val failure = body.second[branch]
        if (hasEffects(block, resume + 1) || body.op(flow.terminator(failure)) != MirOp.BR) return false
        val isUnit = body.heads[resume] ushr 16 != 0
        return returns(body.third[branch], block, resume, isUnit)
    }

    private fun returns(first: Int, origin: Int, result: Int, isUnit: Boolean): Boolean {
        val same = hashSetOf(result)
        val visited = hashSetOf(origin)
        var previous = origin
        var block = first
        while (visited.add(block)) {
            if (hasEffects(block, flow.start(block))) return false
            for (instruction in flow.start(block)..<flow.end(block)) {
                if (body.op(instruction) == MirOp.PHI && incoming(instruction, previous) in same) same.add(instruction)
            }
            val terminator = flow.terminator(block)
            val target = body.first[terminator]
            when (body.op(terminator)) {
                MirOp.RET -> return target in same || isUnit && isUnitObject(target)
                MirOp.BR -> {
                    previous = block
                    block = target
                }
                else -> return false
            }
        }
        return false
    }

    private fun hasEffects(block: Int, from: Int): Boolean = (from..<flow.terminator(block)).any { body.op(it).hasEffect }

    private fun incoming(phi: Int, block: Int): Int {
        val start = body.first[phi]
        val index = (0..<body.second[phi]).first { body.extra[start + it * 2] == block }
        return body.extra[start + index * 2 + 1]
    }

    private fun isUnitObject(value: Int): Boolean = body.op(value) == MirOp.GLOBAL_ADDRESS && body.first[value] == unitObject
}
