package gg.sona.sora.lower.manual

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class PassedValues(private val boxes: PassedBoxes, private val index: Int, private val function: MirFunction, private val reclaim: Int, private val targets: (Int) -> Collection<Int>) {
    private val users = HashMap<Int, ArrayList<Int>>()

    init {
        for (instruction in 0..<function.heads.size) function.forEachOperand(instruction) { users.getOrPut(it) { ArrayList(1) }.add(instruction) }
    }

    fun isPassed(value: Int): Boolean {
        val user = users[value]?.singleOrNull() ?: return false
        return when (function.op(user)) {
            MirOp.RET -> boxes.returns(index)
            MirOp.CALL, MirOp.INVOKE -> position(user, value).let { position -> targets(user).all { boxes.takes(it, position) } }
            else -> false
        }
    }

    fun isFreed(value: Int): Boolean = isPassed(value) || users[value].orEmpty().any { function.op(it) == MirOp.CALL && function.first[it] == reclaim }

    private fun position(call: Int, value: Int): Int = (0..<function.third[call]).first { function.extra[function.second[call] + it] == value }
}
