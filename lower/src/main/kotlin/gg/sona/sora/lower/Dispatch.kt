package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class Dispatch(private val program: ProgramLowering) {
    private val classes = ArrayList<ClassInfo>()
    private val selectors = LinkedHashMap<Declaration, Selector>()
    private val index = InheritanceIndex(program.resolver)
    private var acceptsUnsuspending = false

    fun selector(function: Declaration): Selector = selectors[function] ?: run {
        val signature = program.signature(function)
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.ALWAYS_INLINE.mask
        val thunk = program.declare("dispatch:${function.name}", signature, flags)
        val selector = Selector(function, program.module.functions[thunk], thunk, signature)
        selectors[function] = selector
        index.add(selector)
        candidates(selector).forEach { connect(it, selector) }
        selector
    }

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
        for (selector in selectors.values) {
            when (selector.targets.values.distinct().size) {
                0 -> emitUnreachable(selector)
                1 -> emitDirect(selector)
                else -> emitTable(selector)
            }
        }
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
        val arguments = IntArray(selector.signature.parameters.size, builder::parameter)
        finish(builder, selector, builder.call(selector.targets.values.first(), selector.signature.result.type, *arguments))
    }

    private fun emitTable(selector: Selector) {
        val slot = generateSequence(0) { it + 1 }.first { slot -> selector.targets.keys.all { it.isFree(slot) } }
        selector.targets.forEach { (type, function) -> type.setMethod(slot, function) }
        val builder = MirBuilder(selector.thunk)
        builder.startBlock()
        val arguments = IntArray(selector.signature.parameters.size, builder::parameter)
        val type = builder.toPointer(builder.load(MirType.I32, arguments[0], Int.SIZE_BYTES, AliasGroup.mask(AliasGroup.TYPE)))
        val address = builder.offset(type, ObjectLayout.TABLE_OFFSET + slot * Int.SIZE_BYTES)
        val method = builder.toPointer(builder.load(MirType.I32, address, Int.SIZE_BYTES, MemoryFlag.INVARIANT.mask))
        finish(builder, selector, builder.callIndirect(method, selector.signature.result.type, *arguments))
    }

    private fun finish(builder: MirBuilder, selector: Selector, value: Int) {
        if (selector.signature.result.type == MirType.VOID) builder.ret() else builder.ret(value)
    }
}
