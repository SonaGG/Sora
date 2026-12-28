package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class ForeignFrame(context: LoweringContext) {
    private val program = context.program
    private val builder: MirBuilder = context.builder
    private val heap = context.heap
    private val flow = context.flow
    private var mark = Flow.NONE
    private var scope = Flow.NONE

    fun open(usesStack: Boolean, usesScope: Boolean) {
        scope = if (usesScope) createScope() else Flow.NONE
        mark = if (usesStack) builder.call(program.runtime.foreignMark, MirType.PTR) else Flow.NONE
    }

    fun close() {
        if (!flow.isReachable) return
        if (mark != Flow.NONE) builder.call(program.runtime.foreignRelease, MirType.VOID, mark)
        if (scope != Flow.NONE) flow.call(program.function(clear), MirType.VOID, scope)
    }

    fun text(value: Int): Int = builder.call(program.runtime.foreignString, MirType.PTR, value)

    fun wideText(value: Int): Int = builder.call(program.runtime.foreignWideString, MirType.PTR, value)

    fun allocate(size: Long): Int = builder.call(program.runtime.foreignAllocate, MirType.PTR, builder.const(MirType.I64, size))

    fun pointer(reference: Int): Int {
        val result = flow.join(Representation.POINTER)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, reference, builder.nullRef()))
        flow.jump(result, builder.nullRef(MirType.PTR))
        flow.enterFalse(isNull)
        val selector = program.dispatch.selector(getter)
        flow.jump(result, flow.call(selector.index, MirType.PTR, reference, scope))
        return flow.place(result)
    }

    private fun createScope(): Int {
        val type = program.resolver.classNamed(PACKAGE, "MemScope")
        val info = program.classes.of(type)
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR }
        return heap.allocate(info.typeInfo, info.layout).also { flow.call(program.function(constructor), MirType.VOID, it) }
    }

    private val getter: Declaration
        get() = program.resolver.classNamed(PACKAGE, "CValuesRef").functions.first { it.name == "$PACKAGE/CValuesRef.getPointer" }

    private val clear: Declaration
        get() = program.resolver.classNamed(PACKAGE, "ArenaBase").functions.first { it.name == "$PACKAGE/ArenaBase.clearImpl" }

    private companion object {
        const val PACKAGE = "kotlinx.cinterop"
    }
}
