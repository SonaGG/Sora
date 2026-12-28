package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.mir.MirType

internal class InitializerLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
    private val members: MemberLowering,
) {
    private val program = context.program
    private val source = context.source
    private val builder = context.builder
    private val flow = context.flow

    fun fields(flag: Int, owner: Declaration?, fields: List<Declaration>) {
        start(flag)
        if (owner?.classFlags?.kind == ClassKind.ENUM_CLASS) program.storages.ofEnum(owner).initializer?.let(members::ensure)
        val storage = if (owner == null) program.storages.of(source) else program.storages.of(owner)
        val holder = builder.objectAddress(storage.global)
        for (field in fields) if (flow.isReachable) members.initialize(holder, storage.shape.slot(field))
        if (owner != null && flow.isReachable) program.storages.initializerOfCompanion(owner)?.let(members::ensure)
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
            function.lowerStatement(context.initializer(entry))
        }
        if (flow.isReachable) program.storages.of(type).initializer?.let(members::ensure)
        if (flow.isReachable) program.storages.initializerOfCompanion(type)?.let(members::ensure)
        function.finish()
    }

    private fun start(flag: Int) {
        flow.start()
        builder.store(builder.globalAddress(flag), builder.const(MirType.I8, 1), 1)
    }
}
