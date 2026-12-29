package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class ValueFlow(private val program: ProgramLowering, isMissing: ((Int) -> Boolean)?) {
    private val module = program.module
    private val functions = module.functions
    private val dispatches = program.dispatch.all.associateBy { it.index }
    private val targets = program.dispatch.all.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val contexts = Contexts(module.globals.size)
    private val graph: FlowGraph = FlowGraph(contexts, { fields.leave(it) }, ::visit)
    private val fields: ObjectFields = ObjectFields(graph, contexts, program.fields, isMissing)
    private val array = program.arrays.typeInfo
    private val empty = program.arrays.emptyObject
    private val emptyArray = if (array == null) graph.unknown else graph.nodeOf(fields.hollow(array))
    private val instances = arrayOfNulls<ArrayList<FunctionInstance>>(functions.size)
    private val contextual = HashMap<Long, FunctionInstance>()
    private val sites = ArrayList<FlowSite>()
    private val shared = HashMap<Int, CallSite>()
    private val reached = ArrayDeque<FunctionInstance>()
    private val inert = InertParameters(functions)
    private val reader = FunctionReader(program, graph, contexts, fields, this)

    fun run() {
        if (fields.isActive) for (content in program.fields.contents) fill(content)
        functions.forEachIndexed { index, function -> if (!function.isDeclaration && function.flags and OPEN != 0) open(index) }
        do {
            while (reached.isNotEmpty()) reader.follow(reached.removeFirst())
            graph.run()
        } while (reached.isNotEmpty())
    }

    fun isReached(function: Int): Boolean = instances[function]?.any { it.values != null } == true

    fun types(function: Int, value: Int): TypeSet {
        var result = TypeSet.EMPTY
        for (instance in instances[function].orEmpty()) {
            val node = nodeOf(instance, value)
            if (node == NONE || graph.types(node).isUnknown) return TypeSet.UNKNOWN
            val types = graph.types(node)
            for (index in 0..<types.size) result = result.join(TypeSet.of(contexts.typeOf(types[index])), contexts) {}
        }
        return result
    }

    fun isNeverNull(function: Int, value: Int): Boolean = instances[function].orEmpty().all { instance ->
        val node = nodeOf(instance, value)
        node != NONE && !graph.acceptsNull(node)
    } && !types(function, value).isEmpty

    fun isAlwaysNull(function: Int, value: Int): Boolean {
        val nodes = instances[function].orEmpty().map { nodeOf(it, value) }
        return nodes.any { it != NONE && graph.acceptsNull(it) } && nodes.all { it != NONE && graph.types(it).isEmpty }
    }

    private fun nodeOf(instance: FunctionInstance, value: Int): Int = instance.values?.get(value) ?: NONE

    private fun fill(content: StaticContent) {
        val node = fields.of(content.slot.number)
        if (node != graph.unknown) graph.connect(content.target?.let(::ofObject) ?: graph.nothing, node)
    }

    fun ofObject(global: Int): Int =
        if (global == empty) emptyArray else module.globals[global].relocations.firstOrNull { it.offset == 0 }?.let { graph.nodeOf(it.target) } ?: graph.unknown

    fun instance(index: Int, context: Int = Contexts.NONE): FunctionInstance {
        val function = functions[index]
        val isShared = context == Contexts.NONE || function.isDeclaration
        val known = if (isShared) instances[index]?.firstOrNull { it.context == Contexts.NONE } else contextual[Contexts.pack(index, context)]
        if (known != null) return known
        val result = FunctionInstance(index, if (isShared) Contexts.NONE else context, IntArray(function.parameterTypes.size + 1) { graph.node() })
        if (function.isDeclaration) {
            graph.connect(graph.unknown, result.interfaces.last())
            if (function.name !in ExternalEffects.HARMLESS) for (parameter in function.parameterTypes.indices) graph.connect(result.interfaces[parameter], graph.unknown)
        }
        for (parameter in function.parameterTypes.indices) if (inert.isInert(index, parameter)) graph.connect(graph.unknown, result.interfaces[parameter])
        if (isShared) (instances[index] ?: ArrayList<FunctionInstance>(1).also { instances[index] = it }).add(0, result)
        else {
            contextual[Contexts.pack(index, context)] = result
            (instances[index] ?: ArrayList<FunctionInstance>(1).also { instances[index] = it }).add(result)
        }
        if (!function.isDeclaration && index !in dispatches) reached.addLast(result)
        return result
    }

    fun open(index: Int) {
        val nodes = instance(index).interfaces
        for (parameter in functions[index].parameterTypes.indices) graph.connect(graph.unknown, nodes[parameter])
        graph.connect(nodes.last(), graph.unknown)
        dispatches[index]?.let { open(it) }
    }

    fun watch(site: FlowSite) {
        sites.add(site)
        graph.watch(site.subject, sites.lastIndex)
    }

    fun call(callee: Int, arguments: IntArray, result: Int, fallback: () -> Int) {
        val selector = dispatches[callee]
        val scope = if (fields.isActive) program.scopes[callee] ?: FunctionScope.PROGRAM else FunctionScope.PROGRAM
        val takesReceiver = functions[callee].parameterTypes.firstOrNull() == MirType.REF
        when {
            selector != null -> watch(CallSite(selector, arguments, result))
            scope == FunctionScope.PROGRAM || scope == FunctionScope.RECEIVER && !takesReceiver -> enter(instance(callee), arguments, result, 0)
            !takesReceiver -> enter(instance(callee, fallback()), arguments, result, 0)
            else -> watch(ContextSite(callee, arguments, result, if (scope == FunctionScope.CALL) fallback else SHARED))
        }
    }

    private fun visit(index: Int) {
        when (val site = sites[index]) {
            is CallSite -> dispatch(site)
            is ContextSite -> enter(site)
            is AccessSite -> access(site)
        }
    }

    private fun dispatch(site: CallSite) {
        if (site.isOpen) return
        val types = graph.types(site.subject)
        val targets = targets.getValue(site.selector.index)
        if (!types.isUnknown) {
            for (type in types.toList()) if (site.accept(type)) targets[contexts.typeOf(type)]?.let { enter(site, type, it) }
            return
        }
        site.isOpen = true
        val common = open(site.selector)
        for (parameter in 1..<site.arguments.size) if (common.arguments[parameter] != NONE) graph.connect(site.arguments[parameter], common.arguments[parameter])
        if (site.result != NONE) graph.connect(common.result, site.result)
    }

    private fun open(selector: Selector): CallSite = shared[selector.index] ?: run {
        val nodes = instance(selector.index).interfaces
        val arguments = IntArray(nodes.size - 1) { if (selector.thunk.parameterTypes[it] == MirType.REF) nodes[it] else NONE }
        val site = CallSite(selector, arguments, if (selector.thunk.returnType == MirType.REF) nodes.last() else NONE)
        shared[selector.index] = site
        for ((type, target) in targets.getValue(selector.index)) enter(site, type, target)
        site
    }

    private fun enter(site: CallSite, type: Int, target: Int) {
        val context = if (contexts.isContext(type)) type else Contexts.NONE
        val instance = instance(target, context)
        pass(graph.nodeOf(type), instance, 0)
        enter(instance, site.arguments, site.result, 1)
    }

    private fun enter(instance: FunctionInstance, arguments: IntArray, result: Int, first: Int) {
        val function = functions[instance.function]
        for (index in first..<arguments.size) if (function.parameterTypes[index] == MirType.REF) pass(arguments[index], instance, index)
        if (result != NONE) graph.connect(instance.interfaces.last(), result)
    }

    private fun pass(argument: Int, instance: FunctionInstance, parameter: Int) {
        if (!inert.isInert(instance.function, parameter)) graph.connect(argument, instance.interfaces[parameter])
    }

    private fun enter(site: ContextSite) {
        val types = graph.types(site.subject)
        for (type in types.toList()) if (site.accept(type)) {
            if (contexts.isContext(type) && !fields.isHollow(type)) enter(site, instance(site.callee, type), graph.nodeOf(type)) else enterShared(site, graph.nodeOf(type))
        }
        if (types.isUnknown && !site.isOpen) {
            site.isOpen = true
            enterShared(site, graph.unknown)
        }
        if (graph.acceptsNull(site.subject) && !site.acceptsNull) {
            site.acceptsNull = true
            enterShared(site, graph.nothing)
        }
    }

    private fun enterShared(site: ContextSite, receiver: Int) = enter(site, instance(site.callee, site.fallback()), receiver)

    private fun enter(site: ContextSite, instance: FunctionInstance, receiver: Int) {
        pass(receiver, instance, 0)
        enter(instance, site.arguments, site.result, 1)
    }

    private fun access(site: AccessSite) {
        val types = graph.types(site.subject)
        for (type in types.toList()) if (site.accept(type) && !fields.isHollow(type)) access(site, fields.of(type, site.field, site.isStore))
        if (!types.isUnknown || site.isOpen) return
        site.isOpen = true
        access(site, fields.common(site.field, site.isStore))
    }

    private fun access(site: AccessSite, content: Int) =
        if (site.isStore) graph.connect(site.value, content) else graph.connect(content, site.value)

    companion object {
        const val NONE = -1
        private val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
        private val SHARED = { Contexts.NONE }
    }
}
