package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirType

internal class InitializerLowering(
    context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
    private val members: MemberLowering,
) {
    private val program = context.program
    private val source = context.source
    private val tree = context.tree
    private val builder = context.builder
    private val flow = context.flow

    fun file(flag: Int, fields: List<Declaration>) {
        start(flag)
        val storage = program.storages.of(source)
        val holder = builder.objectAddress(storage.global)
        for (field in fields) if (flow.isReachable) members.initialize(holder, storage.shape.slot(field))
        function.finish()
    }

    fun instance(flag: Int, instance: Int, constructor: Declaration) {
        start(flag)
        calls.invoke(program.function(constructor), program.signature(constructor), intArrayOf(builder.objectAddress(instance)))
        function.finish()
    }

    fun enumEntries(flag: Int, type: Declaration, instances: Map<Declaration, Int>) {
        start(flag)
        for ((entry, instance) in instances) {
            if (!flow.isReachable) return
            function.enterInstance(builder.objectAddress(instance))
            val body = source.file.expressionBody(entry[Slot.INITIALIZER], entry[Slot.START_OFFSET], IrDecoder(tree))
            function.lowerStatement(body)
        }
        if (flow.isReachable) program.storages.initializerOfCompanion(type)?.let(members::ensure)
        function.finish()
    }

    private fun start(flag: Int) {
        flow.start()
        builder.store(builder.globalAddress(flag), builder.const(MirType.I8, 1), 1)
    }
}
