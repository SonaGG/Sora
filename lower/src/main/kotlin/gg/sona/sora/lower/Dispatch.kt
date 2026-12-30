package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class Dispatch(private val program: ProgramLowering) {
    private val classes = ArrayList<ClassInfo>()
    private val selectors = LinkedHashMap<Declaration, Selector>()
    private val index = InheritanceIndex(program.resolver)
    private val choices = HashMap<Pair<Selector, List<Int>>, Int>()
    private val tests = SuspensionTests(program)
    private val thunks = HashMap<Int, Selector>()
    private var acceptsUnsuspending = false

    val all: Collection<Selector> get() = selectors.values

    fun selector(function: Declaration): Selector = selectors[function] ?: run {
        val signature = program.signature(function)
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.ALWAYS_INLINE.mask
        val thunk = program.declare("dispatch:${function.name}", signature, flags)
        program.identify(thunk, function.identity, function.source.unit)
        val selector = Selector(function, program.module.functions[thunk], thunk, signature)
        selectors[function] = selector
        thunks[thunk] = selector
        index.add(selector)
        candidates(selector).forEach { connect(it, selector) }
        selector
    }

    fun suspensionTest(function: Int): Int? = thunks[function]?.takeIf { it.declaration.isSuspend }?.let(tests::of)

    fun add(type: ClassInfo) {
        classes.add(type)
        index.add(type)
        if (acceptsUnsuspending) selectors.values.toList().forEach { connect(type, it) } else index.selectorsOf(type).forEach { connect(type, it) }
    }

    fun inheriting(type: Declaration): List<ClassInfo> = index.classesOf(type)

    fun acceptsUnsuspending() {
        if (acceptsUnsuspending) return
        acceptsUnsuspending = true
        for (selector in selectors.values.toList()) classes.toList().forEach { connect(it, selector) }
    }

    fun complete() {
        tests.complete(selectors.values)
        val shared = ArrayList<Selector>()
        for (selector in selectors.values) {
            when (selector.targets.values.distinct().size) {
                0 -> emitUnreachable(selector)
                1 -> emitDirect(selector)
                else -> if (isTiny(selector)) emitComparisons(selector, selector.thunk, selector.targets.toList()) else shared.add(selector)
            }
        }
        shared.sortedWith(SLOT_ORDER).forEach(::emitTable)
    }

    private fun candidates(selector: Selector): List<ClassInfo> =
        if (acceptsUnsuspending && selector.declaration.isSynthetic) classes.toList() else index.classesOf(selector)

    private fun connect(type: ClassInfo, selector: Selector) {
        if (type in selector.targets) return
        val declaration = selector.declaration
        val target = target(type, selector, declaration) ?: unsuspending(type, selector) ?: return
        selector.targets[type] = target
    }

    private fun target(type: ClassInfo, selector: Selector, declaration: Declaration): Int? {
        val closure = type.closure
        if (closure != null && closure.methods.any { program.resolver.overrides(it, declaration) }) {
            return program.adapt(closure.function, closure.signature, selector.signature, declaration, program.guards.of(type, declaration))
        }
        program.synthetics.member(type, selector)?.let { return it }
        val implementation = type.supertypes.firstNotNullOfOrNull { program.resolver.implementation(it, declaration) } ?: return null
        return program.bridge(implementation, selector.signature, program.guards.of(implementation, declaration))
    }

    private fun unsuspending(type: ClassInfo, selector: Selector): Int? {
        if (!acceptsUnsuspending) return null
        val plain = program.resolver.withoutSuspension(checkNotNull(selector.declaration.owner)) ?: return null
        return target(type, selector, plain.functions.single())
    }

    private fun emitUnreachable(selector: Selector) {
        val builder = MirBuilder(selector.thunk)
        builder.startBlock()
        builder.unreachable()
    }

    private fun emitDirect(selector: Selector) {
        val builder = MirBuilder(selector.thunk)
        builder.startBlock()
        val arguments = IntArray(selector.thunk.parameterTypes.size, builder::parameter)
        finish(builder, selector, builder.call(selector.targets.values.first(), selector.signature.result.type, *arguments))
    }

    private fun isTiny(selector: Selector): Boolean {
        if (program.checksCasts || selector.targets.size > MAXIMUM_COMPARED) return false
        return selector.targets.values.all { isTiny(it, MAXIMUM_DEPTH) }
    }

    private fun isTiny(index: Int, depth: Int): Boolean {
        val function = program.module.functions[index]
        if (function.isDeclaration || function.blockStarts.size > TINY_BLOCKS || function.heads.size > TINY_SIZE) return false
        return (0 until function.heads.size).all { !function.op(it).isCall || isTinyCall(function, it, depth) }
    }

    private fun isTinyCall(function: MirFunction, call: Int, depth: Int): Boolean {
        if (function.op(call) != MirOp.CALL) return false
        val callee = function.first[call]
        return program.module.functions[callee].flags and FunctionFlag.NO_RETURN.mask != 0 || depth > 0 && isTiny(callee, depth - 1)
    }

    fun among(selector: Selector, types: List<Int>): Int? {
        if (types.size > MAXIMUM_COMPARED) return null
        return choices.getOrPut(selector to types) {
            val targets = selector.targets.filterKeys { it.typeInfo in types }
            val groups = targets.entries.groupBy({ it.value }, { it.key }).entries.sortedBy { it.value.size }
            if (groups.size !in 2..MAXIMUM_CHOICES || !groups.all { isTiny(it.key, MAXIMUM_DEPTH) }) return null
            val function = program.declare(selector.thunk.name, selector.signature, selector.thunk.flags)
            program.identify(function, selector.thunk.identity, targets.keys.map { it.name })
            program.module.functions[function].origin = selector.thunk.origin
            emitComparisons(selector, program.module.functions[function], groups.flatMap { (target, types) -> types.map { it to target } })
            function
        }
    }

    private fun emitComparisons(selector: Selector, thunk: MirFunction, entries: List<Pair<ClassInfo, Int>>) {
        val builder = MirBuilder(thunk)
        val heap = HeapEmitter(builder, program.runtime)
        heap.startBlock()
        val arguments = IntArray(selector.thunk.parameterTypes.size, builder::parameter)
        val type = heap.typeInfo(arguments[0])
        entries.forEachIndexed { index, (candidate, function) ->
            if (index < entries.lastIndex) {
                val matches = builder.compare(IntPredicate.EQ, type, builder.globalAddress(candidate.typeInfo))
                builder.branch(matches, builder.nextBlock, builder.nextBlock + 1)
                heap.startBlock()
            }
            finish(builder, selector, builder.call(function, selector.signature.result.type, *arguments))
            if (index < entries.lastIndex) heap.startBlock()
        }
    }

    private fun emitTable(selector: Selector) {
        val slot = generateSequence(0) { it + 1 }.first { slot -> selector.targets.keys.all { it.isFree(slot) } }
        selector.targets.forEach { (type, function) -> type.setMethod(slot, function) }
        val builder = MirBuilder(selector.thunk)
        builder.startBlock()
        val arguments = IntArray(selector.thunk.parameterTypes.size, builder::parameter)
        val type = builder.toPointer(builder.load(MirType.I32, arguments[0], Int.SIZE_BYTES, AliasGroup.mask(AliasGroup.TYPE)))
        val address = builder.offset(type, ObjectLayout.TABLE_OFFSET + slot * Int.SIZE_BYTES)
        val method = builder.toPointer(builder.load(MirType.I32, address, Int.SIZE_BYTES, MemoryFlag.INVARIANT.mask))
        usualTarget(selector)?.let { target ->
            builder.branch(builder.compare(IntPredicate.EQ, method, builder.functionAddress(target)), builder.nextBlock, builder.nextBlock + 1)
            builder.startBlock()
            finish(builder, selector, builder.call(target, selector.signature.result.type, *arguments))
            builder.startBlock()
        }
        finish(builder, selector, builder.callIndirect(method, selector.signature.result.type, *arguments))
    }

    private fun usualTarget(selector: Selector): Int? {
        if (program.checksCasts || selector.declaration !in program.known.identityMembers) return null
        val [target, uses] = selector.targets.values.groupingBy { it }.eachCount().maxBy { it.value }
        return target.takeIf { uses * 2 >= selector.targets.size && !program.module.functions[it].isDeclaration }
    }

    private fun finish(builder: MirBuilder, selector: Selector, value: Int) {
        if (selector.signature.result.type == MirType.VOID) builder.ret() else builder.ret(value)
    }

    private companion object {
        val SLOT_ORDER = compareByDescending<Selector> { it.targets.size.takeHighestOneBit() }.thenBy { it.declaration.name }.thenBy { it.declaration.identity }
        const val MAXIMUM_COMPARED = 4
        const val MAXIMUM_CHOICES = 2
        const val TINY_SIZE = 24
        const val TINY_BLOCKS = 3
        const val MAXIMUM_DEPTH = 2
    }
}
