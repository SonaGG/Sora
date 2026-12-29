package gg.sona.sora.lower

import gg.sona.sora.mir.MirType

internal class ObjectConversions(context: LoweringContext) {
    private val objective = context.program.objective
    private val builder = context.builder
    private val calls = ObjectiveCalls(context)
    private val released = ArrayList<Int>()
    private val kept = ArrayList<Int>()

    fun export(value: Int, type: ForeignType): Int {
        if (type.kind == ForeignKind.OBJECT && !type.isOwned && objective.isObjective(type)) {
            kept.add(value)
            return calls.pointer(value)
        }
        return retained(value, type).also { if (!type.isOwned) released.add(it) }
    }

    fun exportResult(value: Int, type: ForeignType): Int {
        val pointer = retained(value, type)
        return if (type.isOwned) pointer else calls.autoreleased(pointer)
    }

    fun import(value: Int, type: ForeignType): Int {
        if (type.kind == ForeignKind.BLOCK) return calls.wrap(calls.copiedBlock(value), objective.blocks.function(checkNotNull(type.block)))
        objective.converts(type)
        return if (type.isOwned) calls.adopt(value) else calls.toManaged(value)
    }

    fun close() {
        kept.forEach { builder.call(objective.keep, MirType.VOID, it) }
        released.forEach(calls::release)
        kept.clear()
        released.clear()
    }

    private fun retained(value: Int, type: ForeignType): Int {
        if (type.kind != ForeignKind.BLOCK) {
            objective.converts(type)
            return calls.retained(value)
        }
        val signature = checkNotNull(type.block)
        val invoke = builder.functionAddress(objective.blocks.invoker(signature))
        return calls.block(value, invoke, builder.globalAddress(objective.text(ObjectiveEncoding.of(signature))))
    }
}
