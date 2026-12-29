package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class ValueFlow(private val program: ProgramLowering, isMissing: ((Int) -> Boolean)?) {
    private val module = program.module
    private val functions = module.functions
    private val dispatches = arrayOfNulls<Selector>(functions.size).also { all -> program.dispatch.all.forEach { all[it.index] = it } }
    private val targets = program.dispatch.all.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val contexts = Contexts(module.globals.size)
    private val graph: FlowGraph = FlowGraph(contexts, { fields.leave(it) }, ::visit)
    private val fields: ObjectFields = ObjectFields(graph, contexts, program.fields, isMissing)
    private val array = program.arrays.typeInfo
    private val empty = program.arrays.emptyObject
    private val emptyArray = if (array == null) graph.unknown else graph.nodeOf(fields.hollow(array))
    private val instances = arrayOfNulls<ArrayList<FunctionInstance>>(functions.size)
    private val shared = arrayOfNulls<FunctionInstance>(functions.size)
    private val contextual = PairTable()
    private val sites = ArrayList<FlowSite>()
    private val opened = HashMap<Int, CallSite>()
    private val scopes = arrayOfNulls<FunctionScope>(functions.size)
    private val reached = ArrayDeque<FunctionInstance>()
    private val inert = InertParameters(functions) { dispatches[it] != null }
    private val reader = FunctionReader(program, graph, contexts, fields, this)

    fun run() {
        if (fields.isActive) for (content in program.fields.contents) fill(content)
        functions.forEachIndexed { index, function -> if (!function.isDeclaration && function.flags and OPEN != 0) open(index) }
        do {
            while (reached.isNotEmpty()) reader.follow(reached.removeFirst())
            graph.run()
        } while (reached.isNotEmpty())
    }

    fun isReached(function: Int): Boolean = function == reader.allocator || instances[function]?.any { it.values != null } == true

    fun types(function: Int, value: Int): TypeSet {
        var result = TypeSet.EMPTY
        for (instance in instances[function].orEmpty()) {
            val node = nodeOf(instance, value)
            if (node == NONE || graph.types(node).isUnknown) return TypeSet.UNKNOWN
            val types = graph.types(node)
            for (index in 0..<types.size) result = result.join(TypeSet.of(contexts.typeOf(types[index])), contexts)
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
        val all = instances[index] ?: ArrayList<FunctionInstance>(1).also { instances[index] = it }
        if (isShared) shared[index]?.let { return it }
        else contextual[index, context].let { if (it != PairTable.NONE) return all[it] }
        val result = FunctionInstance(index, if (isShared) Contexts.NONE else context, interfaces(index, function))
        if (isShared) shared[index] = result else contextual[index, context] = all.size
        all.add(result)
        if (!function.isDeclaration && dispatches[index] == null) reached.addLast(result)
        return result
    }

    private fun interfaces(index: Int, function: MirFunction): IntArray = IntArray(function.parameterTypes.size + 1) { position ->
        val type = if (position == function.parameterTypes.size) function.returnType else function.parameterTypes[position]
        val isKnown = type == MirType.REF && !function.isDeclaration && (position == function.parameterTypes.size || !inert.isIgnored(index, position))
        if (isKnown) graph.node() else graph.unknown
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
        val scope = if (fields.isActive) scopes[callee] ?: scopeOf(callee).also { scopes[callee] = it } else FunctionScope.PROGRAM
        val takesReceiver = functions[callee].parameterTypes.firstOrNull() == MirType.REF
        when {
            selector != null -> watch(CallSite(selector, arguments, result))
            scope == FunctionScope.PROGRAM || scope == FunctionScope.RECEIVER && !takesReceiver -> enter(instance(callee), arguments, result, 0)
            !takesReceiver -> enter(instance(callee, fallback()), arguments, result, 0)
            else -> watch(ContextSite(callee, arguments, result, if (scope == FunctionScope.CALL) fallback else SHARED))
        }
    }

    private fun scopeOf(function: Int): FunctionScope = when (val scope = program.scopes[function]) {
        null -> FunctionScope.PROGRAM
        FunctionScope.RECEIVER -> if (functions[function].parameterTypes.firstOrNull() == MirType.REF && inert.isInert(function, 0)) FunctionScope.PROGRAM else scope
        else -> if (functions[function].returnType != MirType.REF && inert.areInert(function)) FunctionScope.PROGRAM else scope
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

    private fun open(selector: Selector): CallSite = opened[selector.index] ?: run {
        val nodes = instance(selector.index).interfaces
        val arguments = IntArray(nodes.size - 1) { if (selector.thunk.parameterTypes[it] == MirType.REF) nodes[it] else NONE }
        val site = CallSite(selector, arguments, if (selector.thunk.returnType == MirType.REF) nodes.last() else NONE)
        opened[selector.index] = site
        for ((type, target) in targets.getValue(selector.index)) enter(site, type, target)
        site
    }

    private fun enter(site: CallSite, type: Int, target: Int) {
        val context = if (contexts.isContext(type) && !fields.isHollow(type) && !inert.isInert(target, 0)) type else Contexts.NONE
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
        if (!inert.isIgnored(instance.function, parameter)) graph.connect(argument, instance.interfaces[parameter])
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
