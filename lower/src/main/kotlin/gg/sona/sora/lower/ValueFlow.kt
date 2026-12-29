package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ValueFlow(
    private val module: MirModule,
    private val runtime: RuntimeSymbols,
    selectors: Collection<Selector>,
    private val fields: FieldTable,
    private val isMissing: ((Int) -> Boolean)?,
) {
    private val functions = module.functions
    private val dispatches = selectors.associateBy { it.index }
    private val targets = selectors.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val graph = FlowGraph(::visit)
    private val interfaces = arrayOfNulls<IntArray>(functions.size)
    private val values = arrayOfNulls<IntArray>(functions.size)
    private val slots = IntArray(fields.count + 1) { NONE }
    private val sites = ArrayList<CallSite>()
    private val shared = HashMap<Int, CallSite>()
    private val reached = ArrayDeque<Int>()

    fun run() {
        if (isMissing != null) for (content in fields.contents) fill(content)
        functions.forEachIndexed { index, function -> if (!function.isDeclaration && function.flags and OPEN != 0) open(index) }
        do {
            while (reached.isNotEmpty()) follow(reached.removeFirst())
            graph.run()
        } while (reached.isNotEmpty())
    }

    fun isReached(function: Int): Boolean = values[function] != null

    fun types(function: Int, value: Int): TypeSet = values[function]?.get(value)?.takeIf { it != NONE }?.let(graph::types) ?: TypeSet.UNKNOWN

    fun isNeverNull(function: Int, value: Int): Boolean {
        val node = values[function]?.get(value)?.takeIf { it != NONE } ?: return false
        return !graph.acceptsNull(node) && !graph.types(node).isEmpty
    }

    fun isAlwaysNull(function: Int, value: Int): Boolean {
        val node = values[function]?.get(value)?.takeIf { it != NONE } ?: return false
        return graph.acceptsNull(node) && graph.types(node).isEmpty
    }

    private fun fill(content: StaticContent) {
        val node = field(content.slot.number)
        if (node != graph.unknown) graph.connect(content.target?.let(::ofObject) ?: graph.nothing, node)
    }

    private fun field(number: Int): Int {
        if (number == 0 || isMissing == null || !fields.isTracked(number)) return graph.unknown
        if (slots[number] == NONE) slots[number] = graph.node().also { if (isMissing(number)) graph.connect(graph.nothing, it) }
        return slots[number]
    }

    private fun ofObject(global: Int): Int =
        module.globals[global].relocations.firstOrNull { it.offset == 0 }?.let { graph.nodeOf(it.target) } ?: graph.unknown

    private fun nodes(index: Int): IntArray = interfaces[index] ?: run {
        val function = functions[index]
        val result = IntArray(function.parameterTypes.size + 1) { graph.node() }
        if (function.isDeclaration) graph.connect(graph.unknown, result.last())
        interfaces[index] = result
        if (!function.isDeclaration && index !in dispatches) reached.addLast(index)
        result
    }

    private fun open(index: Int) {
        val nodes = nodes(index)
        for (parameter in functions[index].parameterTypes.indices) graph.connect(graph.unknown, nodes[parameter])
        dispatches[index]?.let { open(it) }
    }

    private fun follow(index: Int) {
        val function = functions[index]
        val own = nodes(index)
        val nodes = IntArray(function.heads.size) { NONE }
        values[index] = nodes
        for (instruction in nodes.indices) {
            val op = function.op(instruction)
            if (op == MirOp.FUNCTION_ADDRESS) open(function.first[instruction])
            if (isReference(function.type(instruction)) || op == MirOp.CALL || op == MirOp.INVOKE) nodes[instruction] = node(function, instruction, own, nodes)
        }
        for (instruction in nodes.indices) constrain(function, instruction, own.last(), nodes)
    }

    private fun node(function: MirFunction, instruction: Int, own: IntArray, nodes: IntArray): Int {
        val first = function.first[instruction]
        return when (function.op(instruction)) {
            MirOp.PARAM -> own[first]
            MirOp.NULL -> graph.nothing
            MirOp.GLOBAL_ADDRESS -> ofObject(first)
            MirOp.TO_POINTER -> if (function.second[instruction] != 0) graph.nodeOf(function.second[instruction] - 1) else graph.unknown
            MirOp.ENCODE, MirOp.DECODE -> nodes[first].takeIf { it != NONE } ?: graph.unknown
            MirOp.LOAD, MirOp.ATOMIC_EXCHANGE, MirOp.COMPARE_EXCHANGE -> field(fieldAt(function, first))
            MirOp.PHI, MirOp.SELECT -> graph.node()
            MirOp.CALL, MirOp.INVOKE -> call(function, instruction, nodes)
            else -> graph.unknown
        }
    }

    private fun fieldAt(function: MirFunction, address: Int): Int = if (function.op(address) == MirOp.OFFSET) function.third[address] else 0

    private fun call(function: MirFunction, instruction: Int, nodes: IntArray): Int {
        val callee = function.first[instruction]
        if (callee == runtime.create || callee == runtime.allocate) {
            val argument = function.extra[function.second[instruction]]
            return if (function.op(argument) == MirOp.GLOBAL_ADDRESS) graph.nodeOf(function.first[argument]) else graph.unknown
        }
        val result = if (callee in dispatches) graph.node() else nodes(callee).last()
        return if (isReference(function.type(instruction))) result else NONE
    }

    private fun constrain(function: MirFunction, instruction: Int, result: Int, nodes: IntArray) {
        when (function.op(instruction)) {
            MirOp.PHI -> if (nodes[instruction] != NONE) function.forEachOperand(instruction) { graph.connect(known(nodes, it), nodes[instruction]) }
            MirOp.SELECT -> if (nodes[instruction] != NONE) {
                graph.connect(known(nodes, function.second[instruction]), nodes[instruction])
                graph.connect(known(nodes, function.third[instruction]), nodes[instruction])
            }
            MirOp.STORE, MirOp.ATOMIC_EXCHANGE -> write(function, instruction, function.second[instruction], nodes)
            MirOp.COMPARE_EXCHANGE -> write(function, instruction, function.third[instruction], nodes)
            MirOp.RET -> if (function.returnType == MirType.REF) graph.connect(known(nodes, function.first[instruction]), result)
            MirOp.CALL, MirOp.INVOKE -> enter(function, instruction, nodes)
            else -> Unit
        }
    }

    private fun write(function: MirFunction, instruction: Int, value: Int, nodes: IntArray) {
        if (!isReference(function.type(value))) return
        val node = field(fieldAt(function, function.first[instruction]))
        if (node != graph.unknown) graph.connect(known(nodes, value), node)
    }

    private fun enter(function: MirFunction, instruction: Int, nodes: IntArray) {
        val callee = function.first[instruction]
        val arguments = IntArray(function.third[instruction]) { known(nodes, function.extra[function.second[instruction] + it]) }
        val selector = dispatches[callee]
        if (selector == null) return if (functions[callee].isDeclaration) Unit else pass(arguments, callee, 0)
        sites.add(CallSite(selector, arguments, nodes[instruction]))
        graph.watch(arguments[0], sites.lastIndex)
    }

    private fun pass(arguments: IntArray, callee: Int, first: Int) {
        val nodes = nodes(callee)
        for (index in first..<arguments.size) if (functions[callee].parameterTypes[index] == MirType.REF) graph.connect(arguments[index], nodes[index])
    }

    private fun visit(index: Int) {
        val site = sites[index]
        if (site.isOpen) return
        val types = graph.types(site.arguments[0])
        val targets = targets.getValue(site.selector.index)
        if (!types.isUnknown) {
            for (type in types.toList()) if (site.accept(type)) targets[type]?.let { enter(site, type, it) }
            return
        }
        site.isOpen = true
        val common = open(site.selector)
        for (parameter in 1..<site.arguments.size) if (common.arguments[parameter] != NONE) graph.connect(site.arguments[parameter], common.arguments[parameter])
        if (site.result != NONE) graph.connect(common.result, site.result)
    }

    private fun open(selector: Selector): CallSite = shared[selector.index] ?: run {
        val nodes = nodes(selector.index)
        val arguments = IntArray(nodes.size - 1) { if (selector.thunk.parameterTypes[it] == MirType.REF) nodes[it] else NONE }
        val site = CallSite(selector, arguments, if (selector.thunk.returnType == MirType.REF) nodes.last() else NONE)
        shared[selector.index] = site
        for ((type, target) in targets.getValue(selector.index)) enter(site, type, target)
        site
    }

    private fun enter(site: CallSite, type: Int, target: Int) {
        val nodes = nodes(target)
        graph.connect(graph.nodeOf(type), nodes[0])
        for (parameter in 1..<site.arguments.size) {
            if (functions[target].parameterTypes[parameter] == MirType.REF) graph.connect(site.arguments[parameter], nodes[parameter])
        }
        if (site.result != NONE) graph.connect(nodes.last(), site.result)
    }

    private fun known(nodes: IntArray, value: Int): Int = if (value == MirFunction.NO_VALUE || nodes[value] == NONE) graph.unknown else nodes[value]

    private fun isReference(type: MirType): Boolean = type == MirType.REF || type == MirType.NARROW

    private companion object {
        const val NONE = -1
        val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
    }
}
