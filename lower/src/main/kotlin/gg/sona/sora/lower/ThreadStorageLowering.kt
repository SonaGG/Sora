package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirType

internal class ThreadStorageLowering(private val context: LoweringContext, private val function: FunctionLowering, private val calls: CallLowering) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun access(index: Int, creator: Int) {
        flow.start()
        val missing = flow.join()
        val storages = heap.threadLocals()
        val hasStorages = flow.split(builder.compare(IntPredicate.NE, storages, builder.nullRef()))
        val instance = heap.loadReference(storages, ArrayType.Array.dataOffset + index * Int.SIZE_BYTES)
        val isCreated = flow.split(builder.compare(IntPredicate.NE, instance, builder.nullRef()))
        function.returnValue(instance)
        flow.enterFalse(isCreated)
        flow.jump(missing)
        flow.enterFalse(hasStorages)
        flow.jump(missing)
        flow.place(missing)
        function.returnValue(flow.call(creator, MirType.REF))
    }

    fun create(index: Int, type: Declaration?, typeInfo: Int, layout: ObjectLayout, shared: LazyInitializer?, initialize: (Int) -> Unit) {
        flow.start()
        val hasFailed = flow.split(builder.call(program.external(HAS, GETTER), MirType.I1, builder.const(MirType.I32, index + 1L)))
        flow.fail(program.initializations.reject, program.initializations.typeOf(builder, type))
        flow.enterFalse(hasFailed)
        val instance = heap.allocate(typeInfo, layout)
        calls.invoke(program.external(SET, SETTER), SETTER, intArrayOf(builder.const(MirType.I32, index.toLong()), instance))
        val onFailure = flow.join()
        flow.handler = onFailure
        initialize(instance)
        flow.handler = null
        if (flow.isReachable) function.returnValue(instance)
        if (onFailure.edges.isEmpty()) return
        flow.place(onFailure)
        if (shared != null) program.initializations.invalidate(builder, shared.flag)
        flow.fail(program.initializations.failThread, builder.const(MirType.I32, index.toLong()))
    }

    companion object {
        const val SET = "sora_set_thread_local"
        private const val HAS = "sora_has_thread_local"
        private val GETTER = Signature(listOf(Representation.INT), Representation.BOOLEAN)
        val SETTER = Signature(listOf(Representation.INT, Representation.REFERENCE), Representation.UNIT)
    }
}
