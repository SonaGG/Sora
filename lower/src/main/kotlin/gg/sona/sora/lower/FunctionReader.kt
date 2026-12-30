package gg.sona.sora.lower

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FunctionReader(
    private val program: ProgramLowering,
    private val graph: FlowGraph,
    private val contexts: Contexts,
    private val fields: ObjectFields,
    private val flow: ValueFlow,
) {
    private val functions = program.module.functions
    private val runtime = program.runtime
    private val array = program.arrays.typeInfo
    val allocator = program.arrays.allocatorOf(ArrayType.Array)
    private val outlines = HashMap<Int, IntArray>()
    private val copy = program.runtime.copyFunction
    private val effects = ExternalEffects(graph, flow::watch)

    fun follow(instance: FunctionInstance) {
        val function = functions[instance.function]
        val nodes = IntArray(function.heads.size)
        nodes.fill(NONE)
        instance.values = nodes
        val outline = outlines.getOrPut(instance.function) { outline(function) }
        for (instruction in outline) {
            val op = function.op(instruction)
            if (op == MirOp.FUNCTION_ADDRESS) flow.open(function.first[instruction])
            if (isReference(function.type(instruction))) nodes[instruction] = node(instance, function, instruction, nodes)
        }
        for (instruction in outline) constrain(instance, function, instruction, nodes)
    }

    private fun outline(function: MirFunction): IntArray {
        val result = IntBuffer(function.heads.size)
        for (instruction in 0..<function.heads.size) if (matters(function, instruction)) result.add(instruction)
        result.trim()
        return result.array()
    }

    private fun matters(function: MirFunction, instruction: Int): Boolean = when (function.op(instruction)) {
        MirOp.CONST, MirOp.ICMP, MirOp.BR, MirOp.COND_BR -> false
        MirOp.STORE -> isReference(function.type(function.second[instruction]))
        MirOp.RET -> function.returnType == MirType.REF
        MirOp.LOAD, MirOp.PHI, MirOp.SELECT, MirOp.OFFSET, MirOp.INDEX -> isReference(function.type(instruction))
        else -> true
    }

    private fun node(instance: FunctionInstance, function: MirFunction, instruction: Int, nodes: IntArray): Int {
        val first = function.first[instruction]
        return when (function.op(instruction)) {
            MirOp.PARAM -> instance.interfaces[first]
            MirOp.NULL -> graph.nothing
            MirOp.GLOBAL_ADDRESS -> flow.ofObject(first)
            MirOp.TO_POINTER -> if (function.second[instruction] != 0) graph.nodeOf(function.second[instruction] - 1) else graph.unknown
            MirOp.ENCODE, MirOp.DECODE, MirOp.OFFSET, MirOp.INDEX -> if (nodes[first] == NONE) graph.node() else nodes[first]
            MirOp.LOAD, MirOp.ATOMIC_EXCHANGE, MirOp.COMPARE_EXCHANGE -> fieldAt(function, first).let { if (fields.isDistinct(it)) graph.node() else fields.of(it) }
            MirOp.PHI, MirOp.SELECT -> graph.node()
            MirOp.KNOWN -> program.trusted.typeOf(function.second[instruction])?.let { graph.known(it, function.third[instruction] != 0) } ?: graph.node()
            MirOp.CALL, MirOp.INVOKE -> created(instance, function, instruction) ?: graph.node()
            else -> graph.unknown
        }
    }

    private fun created(instance: FunctionInstance, function: MirFunction, call: Int): Int? {
        val callee = function.first[call]
        val type = when (callee) {
            runtime.create, runtime.allocate -> {
                val argument = function.extra[function.second[call]]
                if (function.op(argument) == MirOp.GLOBAL_ADDRESS) function.first[argument] else return graph.unknown
            }
            allocator -> array ?: return graph.unknown
            else -> return if (array != null && callee == copy) graph.nodeOf(identify(instance, call, array)) else null
        }
        return graph.nodeOf(identify(instance, call, type))
    }

    private fun identify(instance: FunctionInstance, call: Int, type: Int): Int = when {
        !fields.isActive || type != array && !program.fields.hasIdentity(type) -> type
        type == array && instance.context != NONE && contexts.typeOf(instance.context) == array -> instance.context
        else -> contexts.of(instance.function, call, instance.context, type)
    }

    private fun fieldAt(function: MirFunction, address: Int): Int = when (function.op(address)) {
        MirOp.OFFSET -> function.third[address]
        MirOp.INDEX -> function.first[address].let { if (function.op(it) == MirOp.OFFSET) function.third[it] else 0 }
        else -> 0
    }

    private fun constrain(instance: FunctionInstance, function: MirFunction, instruction: Int, nodes: IntArray) {
        val first = function.first[instruction]
        val second = function.second[instruction]
        val node = nodes[instruction]
        when (function.op(instruction)) {
            MirOp.PARAM, MirOp.NULL, MirOp.GLOBAL_ADDRESS, MirOp.TO_POINTER, MirOp.ICMP, MirOp.FUNCTION_ADDRESS -> Unit
            MirOp.PHI -> if (node != NONE) function.forEachOperand(instruction) { graph.connect(known(nodes, it), node) }
            MirOp.SELECT -> if (node != NONE) {
                graph.connect(known(nodes, second), node)
                graph.connect(known(nodes, function.third[instruction]), node)
            }
            MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.OFFSET, MirOp.INDEX -> if (node != NONE) graph.connect(known(nodes, first), node)
            MirOp.LOAD -> if (node != NONE) access(function, first, node, nodes, isStore = false)
            MirOp.STORE -> if (isReference(function.type(second))) access(function, first, known(nodes, second), nodes, isStore = true)
            MirOp.ATOMIC_EXCHANGE -> exchange(function, instruction, second, nodes)
            MirOp.COMPARE_EXCHANGE -> exchange(function, instruction, function.third[instruction], nodes)
            MirOp.RET -> if (function.returnType == MirType.REF) graph.connect(known(nodes, first), instance.interfaces.last())
            MirOp.CALL, MirOp.INVOKE -> call(instance, function, instruction, nodes)
            else -> function.forEachOperand(instruction) { if (nodes[it] != NONE) graph.connect(nodes[it], graph.unknown) }
        }
    }

    private fun exchange(function: MirFunction, instruction: Int, value: Int, nodes: IntArray) {
        if (nodes[instruction] == NONE) return
        access(function, function.first[instruction], nodes[instruction], nodes, isStore = false)
        access(function, function.first[instruction], known(nodes, value), nodes, isStore = true)
    }

    private fun access(function: MirFunction, address: Int, value: Int, nodes: IntArray, isStore: Boolean) {
        val field = fieldAt(function, address)
        if (fields.isDistinct(field)) return flow.watch(AccessSite(nodes[address], field, value, isStore))
        val content = fields.of(field)
        if (isStore) graph.connect(value, content)
        if (content == graph.unknown && nodes[address] != NONE) graph.connect(nodes[address], graph.unknown)
    }

    private fun call(instance: FunctionInstance, function: MirFunction, instruction: Int, nodes: IntArray) {
        val callee = function.first[instruction]
        if (callee == runtime.create || callee == runtime.allocate || callee == allocator) return
        val arguments = IntArray(function.third[instruction]) { index -> function.extra[function.second[instruction] + index].let { if (isReference(function.type(it))) known(nodes, it) else graph.nothing } }
        val result = nodes[instruction]
        when {
            callee == copy -> effects.copy(arguments[0], result)
            functions[callee].isDeclaration -> {
                if (result != NONE) graph.connect(graph.unknown, result)
                effects.apply(functions[callee].name, arguments)
            }
            else -> flow.call(callee, arguments, result, { filled(instance, instruction) }) { contexts.of(instance.function, instruction, instance.context) }
        }
    }

    private fun filled(instance: FunctionInstance, call: Int): Int {
        val type = array ?: return NONE
        if (instance.context != NONE && contexts.typeOf(instance.context) == type) return instance.context
        val site = functions[instance.function].heads.size + call
        return contexts.of(instance.function, site, instance.context, type).takeIf(contexts::isContext) ?: NONE
    }

    private fun known(nodes: IntArray, value: Int): Int = if (value == MirFunction.NO_VALUE || nodes[value] == NONE) graph.unknown else nodes[value]

    private fun isReference(type: MirType): Boolean = type == MirType.REF || type == MirType.NARROW

    private companion object {
        const val NONE = -1
    }
}
