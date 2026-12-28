package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class Dispatch(private val program: ProgramLowering) {
    private val classes = ArrayList<ClassInfo>()
    private val selectors = LinkedHashMap<Declaration, Selector>()

    fun selector(function: Declaration): Selector = selectors[function] ?: run {
        val signature = program.signature(function)
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.ALWAYS_INLINE.mask
        val thunk = program.declare("dispatch:${function.name}", signature, flags)
        val selector = Selector(function, program.module.functions[thunk], thunk, signature)
        selectors[function] = selector
        classes.toList().forEach { connect(it, selector) }
        selector
    }

    fun add(type: ClassInfo) {
        classes.add(type)
        selectors.values.toList().forEach { connect(type, it) }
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

    private fun connect(type: ClassInfo, selector: Selector) {
        if (type in selector.targets) return
        val closure = type.closure
        if (closure != null && closure.methods.any { program.resolver.overrides(it, selector.declaration) }) {
            selector.targets[type] = program.adapt(closure.function, closure.signature, selector.signature, selector.declaration, program.guards.of(type, selector.declaration))
            return
        }
        program.synthetics.member(type, selector)?.let {
            selector.targets[type] = it
            return
        }
        val implementation = type.supertypes.firstNotNullOfOrNull { program.resolver.implementation(it, selector.declaration) } ?: return
        selector.targets[type] = program.bridge(implementation, selector.signature, program.guards.of(implementation, selector.declaration))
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
