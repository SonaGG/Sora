package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.RuntimeSymbols
import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FlatUses(
    private val index: Int,
    private val function: MirFunction,
    private val nodes: FlatNodes,
    private val fields: Map<Int, FieldPlan>,
    private val results: Map<Int, ResultPlan>,
    private val runtime: RuntimeSymbols,
) {
    private val result = results[index]
    private val isDescribing = function.flags and FunctionFlag.ALLOCATION_FREE.mask == 0 && DESCRIPTIONS.any(function.name::endsWith)
    private val flow by lazy(LazyThreadSafetyMode.NONE) { ControlFlow(function) }

    fun find(contents: FlatContents, isFixed: Boolean) {
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.PARAM -> if (function.type(instruction) == MirType.REF && contents.of(index, instruction) != null) {
                val node = nodes.add(index, instruction, NodeKind.RECEIVED)
                if (isFixed) nodes.box(node)
            }
            MirOp.LOAD -> fields[FlatFields.fieldAt(function, function.first[instruction])]?.let { plan ->
                val node = nodes.add(index, instruction, NodeKind.LOADED)
                if (!isDescribing) plan.loads.add(node)
                nodes.tell(plan.node, node)
                nodes.place(node, plan.node)
            }
            MirOp.PHI -> if (isReference(function.type(instruction)) && contents.ofNullable(index, instruction) != null) {
                val node = nodes.add(index, instruction, NodeKind.MERGED)
                if (isEnteredByCall(instruction) || contents.of(index, instruction) == null && !isMergeOfPresent(contents, instruction)) nodes.keep(node)
            }
            MirOp.SELECT -> if (isReference(function.type(instruction)) && contents.of(index, instruction) != null) nodes.add(index, instruction, NodeKind.MERGED)
            MirOp.CALL, MirOp.INVOKE -> call(contents, instruction)
            else -> Unit
        }
    }

    private fun call(contents: FlatContents, call: Int) {
        val callee = function.first[call]
        if (callee == runtime.create) {
            val type = function.extra[function.second[call]]
            if (function.op(type) == MirOp.GLOBAL_ADDRESS && contents.ofType(function.first[type]) != null) nodes.add(index, call, NodeKind.CREATED)
            return
        }
        val plan = results[callee] ?: return
        val node = nodes.add(index, call, NodeKind.CALLED)
        plan.calls.add(node)
        nodes.tell(plan.node, node)
        nodes.place(node, plan.node)
        if (function.op(call) == MirOp.INVOKE && !isFollowed(call)) nodes.keep(plan.node)
    }

    private fun isFollowed(invoke: Int): Boolean {
        val next = function.extra[function.second[invoke] + function.third[invoke]]
        return next > flow.block(invoke) && flow.predecessors(next).size == 1 && function.op(flow.start(next)) != MirOp.PHI
    }

    private fun isMergeOfPresent(contents: FlatContents, phi: Int): Boolean = (0..<function.second[phi]).all {
        val value = function.extra[function.first[phi] + it * 2 + 1]
        val root = rootOf(function, value)
        function.op(root) == MirOp.NULL || contents.of(index, value) != null
    }

    private fun isEnteredByCall(phi: Int): Boolean = (0..<function.second[phi]).any {
        val value = rootOf(function, function.extra[function.first[phi] + it * 2 + 1])
        function.op(value) == MirOp.INVOKE && flow.block(value) == function.extra[function.first[phi] + it * 2]
    }

    fun follow() {
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.OFFSET -> Unit
            MirOp.LOAD -> load(instruction)
            MirOp.STORE -> store(instruction)
            MirOp.PHI, MirOp.SELECT -> merge(instruction)
            MirOp.RET -> leave(function.first[instruction])
            MirOp.CALL, MirOp.INVOKE -> pass(instruction)
            MirOp.ICMP -> compare(function.first[instruction], function.second[instruction])
            else -> function.forEachOperand(instruction, ::keep)
        }
    }

    private fun load(load: Int) {
        val address = function.first[load]
        val node = holderOf(address)
        when {
            node == FlatNodes.NONE -> keep(address)
            function.third[address] != 0 -> if (function.detail(load) and MemoryFlag.VOLATILE.mask != 0) nodes.keep(node)
            function.detail(load) and MemoryFlag.RELAXED.mask != 0 -> nodes.box(node)
            else -> nodes.keep(node)
        }
    }

    private fun store(store: Int) {
        val address = function.first[store]
        val value = function.second[store]
        val node = holderOf(address)
        if (node == FlatNodes.NONE) keep(address) else if (function.third[address] != 0) nodes.box(node) else nodes.keep(node)
        val plan = fields[FlatFields.fieldAt(function, address)] ?: return keep(value)
        val stored = nodeOf(value)
        if (stored == FlatNodes.NONE) return
        nodes.link(plan.node, stored)
        plan.stored.add(stored)
    }

    private fun merge(merge: Int) {
        val node = nodes[index, merge]
        if (node == FlatNodes.NONE) return function.forEachOperand(merge, ::keep)
        val condition = if (function.op(merge) == MirOp.SELECT) function.first[merge] else MirFunction.NO_VALUE
        function.forEachOperand(merge) {
            val operand = nodeOf(it)
            if (operand != FlatNodes.NONE) nodes.link(node, operand) else if (it != condition && function.op(rootOf(function, it)) != MirOp.NULL) nodes.mix(node)
        }
    }

    private fun leave(value: Int) {
        if (value == MirFunction.NO_VALUE) return
        if (result == null) return keep(value)
        val node = nodeOf(value)
        if (node == FlatNodes.NONE) {
            result.returnsUnknown = true
            return
        }
        nodes.link(result.node, node)
        result.returned.add(node)
    }

    private fun pass(call: Int) {
        val callee = function.first[call]
        repeat(function.third[call]) { position ->
            val argument = function.extra[function.second[call] + position]
            val node = nodeOf(argument)
            if (node == FlatNodes.NONE) return@repeat keep(argument)
            val parameter = nodes[callee, position]
            if (callee == runtime.remember) nodes.box(node)
            else if (parameter == FlatNodes.NONE || nodes.kind(parameter) != NodeKind.RECEIVED) nodes.keep(node)
            else nodes.link(parameter, node)
        }
    }

    private fun compare(left: Int, right: Int) {
        if (function.op(left) != MirOp.NULL) keep(right)
        if (function.op(right) != MirOp.NULL) keep(left)
    }

    private fun keep(value: Int) {
        if (value < 0) return
        val node = nodeOf(if (function.op(value) == MirOp.OFFSET || function.op(value) == MirOp.INDEX) function.first[value] else value)
        if (node != FlatNodes.NONE) nodes.keep(node)
    }

    private fun holderOf(address: Int): Int = if (function.op(address) == MirOp.OFFSET) nodeOf(function.first[address]) else FlatNodes.NONE

    private fun nodeOf(value: Int): Int = nodes[index, rootOf(function, value)]

    companion object {
        private val DESCRIPTIONS = listOf(".toString", ".hashCode", ".equals")
        private val ALIASES = setOf(MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN)

        fun rootOf(function: MirFunction, value: Int): Int {
            var root = value
            while (function.op(root) in ALIASES) root = function.first[root]
            return root
        }

        fun isReference(type: MirType): Boolean = type == MirType.REF || type == MirType.NARROW
    }
}
