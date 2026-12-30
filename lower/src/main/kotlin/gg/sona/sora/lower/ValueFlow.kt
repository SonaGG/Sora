package gg.sona.sora.lower

import gg.sona.sora.lower.survey.IdentityUse
import gg.sona.sora.lower.survey.RuntimeEffects
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class ValueFlow(private val program: ProgramLowering, isMissing: ((Int) -> Boolean)?, private val leaks: Leaks? = null) {
    private val module = program.module
    private val functions = module.functions
    private val dispatches = arrayOfNulls<Selector>(functions.size).also { all -> program.dispatch.all.forEach { all[it.index] = it } }
    private val targets = program.dispatch.all.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val contexts = Contexts(module.globals.size, typeLimit = if (leaks == null) Contexts.TYPES else PRECISE_TYPES)
    private val graph: FlowGraph = FlowGraph(contexts, { fields.leave(it) }, ::visit)
    private val fields: ObjectFields = ObjectFields(graph, contexts, program.fields, isMissing)
    private val array = program.arrays.typeInfo
    private val empty = program.arrays.emptyObject
    private val emptyArray = if (array == null) graph.unknown else graph.nodeOf(fields.hollow(array))
    private val holders = HashMap<Int, Int>()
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
        graph.leaks = leaks
        if (fields.isActive) fill()
        functions.forEachIndexed { index, function -> if (!function.isDeclaration && function.flags and OPEN != 0) open(index) }
        do {
            while (reached.isNotEmpty()) reader.follow(reached.removeFirst())
            graph.run()
        } while (leaks?.proceed() == true || reached.isNotEmpty())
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

    private fun fill() {
        for ((global, contents) in program.fields.contents) for (content in contents) fill(global, content.slot.number, content.target)
        for ((index, global) in module.globals.withIndex()) {
            if (index == empty || array == null || typeOf(index) != array) continue
            fill(index, FieldTable.ELEMENTS, null)
            for (relocation in global.relocations) if (relocation.offset != 0) fill(index, FieldTable.ELEMENTS, relocation.target)
        }
    }

    private fun fill(global: Int, field: Int, target: Int?) {
        val holder = holderOf(global) ?: return
        val node = if (fields.isDistinct(field)) fields.of(holder, field, isStore = true) else fields.of(field)
        if (node != graph.unknown) graph.connect(target?.let(::ofObject) ?: graph.nothing, node)
    }

    fun ofObject(global: Int): Int = if (global == empty) emptyArray else holderOf(global)?.let(graph::nodeOf) ?: graph.unknown

    private fun typeOf(global: Int): Int? = if (module.globals[global].isObject) module.globals[global].relocations.firstOrNull { it.offset == 0 }?.target else null

    private fun holderOf(global: Int): Int? {
        val type = typeOf(global) ?: return null
        val isDistinct = fields.isActive && (type == array || program.fields.hasIdentity(type))
        return if (isDistinct) holders.getOrPut(global) { contexts.special(type) } else type
    }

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
        val isKnown = type == MirType.REF && !function.isDeclaration && (position == function.parameterTypes.size || !isIgnored(index, position))
        if (isKnown) graph.node() else graph.unknown
    }

    private fun isIgnored(function: Int, parameter: Int): Boolean =
        (leaks == null || functions[function].name == IdentityUse.DEFAULT_EQUALS) && inert.isIgnored(function, parameter)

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

    fun call(callee: Int, arguments: IntArray, result: Int, whenHollow: () -> Int, fallback: () -> Int) {
        val selector = dispatches[callee]
        val scope = if (fields.isActive) scopes[callee] ?: scopeOf(callee).also { scopes[callee] = it } else FunctionScope.PROGRAM
        val takesReceiver = functions[callee].parameterTypes.firstOrNull() == MirType.REF
        when {
            selector != null -> watch(CallSite(selector, arguments, result))
            scope == FunctionScope.PROGRAM || scope == FunctionScope.RECEIVER && !takesReceiver -> enter(instance(callee), arguments, result, 0)
            !takesReceiver -> enter(instance(callee, fallback()), arguments, result, 0)
            else -> watch(if (scope == FunctionScope.CALL) ContextSite(callee, arguments, result, fallback, fallback) else ContextSite(callee, arguments, result, SHARED, whenHollow))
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
        for ((type, target) in targets.getValue(selector.index)) if (leaks == null) enter(site, type, target) else leaks.whenLeaked(type) { enter(site, type, target) }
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
        if (isIgnored(instance.function, parameter)) return
        val function = functions[instance.function]
        graph.connect(argument, if (function.isDeclaration && RuntimeEffects.isBorrowing(function.name)) graph.borrowed else instance.interfaces[parameter])
    }

    private fun enter(site: ContextSite) {
        val types = graph.types(site.subject)
        for (type in types.toList()) if (site.accept(type)) {
            val context = when {
                fields.isHollow(type) -> site.whenHollow()
                contexts.isContext(type) -> type
                else -> site.fallback()
            }
            enter(site, instance(site.callee, context), graph.nodeOf(type))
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
        private const val PRECISE_TYPES = 64
        private val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
        private val SHARED = { Contexts.NONE }
    }
}
