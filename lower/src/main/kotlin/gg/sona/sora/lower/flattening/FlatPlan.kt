package gg.sona.sora.lower.flattening

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class FlatPlan(
    private val nodes: FlatNodes,
    private val contents: FlatContents,
    val layouts: FlatLayouts,
    private val results: Map<Int, FlatContent>,
) {
    fun resultOf(function: Int): FlatContent? = results[function]

    fun receivedBy(function: Int, position: Int): FlatContent? {
        val node = nodes[function, position]
        return if (node != FlatNodes.NONE && nodes.kind(node) == NodeKind.RECEIVED && nodes.isUseful(node)) contents.of(function, position) else null
    }

    fun mergedAt(function: Int, value: Int): FlatContent? {
        val node = nodes[function, value]
        return if (node != FlatNodes.NONE && nodes.isUseful(node)) contents.ofNullable(function, value) else null
    }

    fun isNullable(function: Int, value: Int): Boolean = contents.of(function, value) == null

    fun isBoxed(function: Int, value: Int): Boolean = nodes.isBoxed(nodes[function, value])

    fun isChanged(index: Int, function: MirFunction): Boolean = resultOf(index) != null || (0..<function.heads.size).any { instruction ->
        when (function.op(instruction)) {
            MirOp.PARAM -> receivedBy(index, instruction) != null
            MirOp.LOAD, MirOp.STORE -> layouts.field(FlatFields.fieldAt(function, function.first[instruction])) != null
            MirOp.PHI, MirOp.SELECT -> mergedAt(index, instruction) != null
            MirOp.CALL, MirOp.INVOKE -> isChanged(function, instruction)
            else -> false
        }
    }

    fun isChanged(function: MirFunction, call: Int): Boolean {
        val callee = function.first[call]
        return resultOf(callee) != null || (0..<function.third[call]).any { receivedBy(callee, it) != null }
    }
}
