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

    fun fields(flag: Int, owner: Declaration?, fields: List<Declaration>) = guarded(flag, owner) {
        if (owner?.classFlags?.kind == ClassKind.ENUM_CLASS) program.storages.ofEnum(owner).initializer?.let(members::ensure)
        initialize(owner, fields)
        if (owner != null && flow.isReachable) program.storages.initializerOfCompanion(owner)?.let(members::ensure)
    }

    fun eagerFields(fields: List<Declaration>) {
        flow.start()
        initialize(null, fields)
        function.finish()
    }

    fun instance(flag: Int, instance: Int, constructor: Declaration) = guarded(flag, constructor.owner) { construct(builder.objectAddress(instance), constructor) }

    fun construct(instance: Int, constructor: Declaration) {
        calls.invoke(program.function(constructor), program.signature(constructor), intArrayOf(instance))
    }

    fun fields(holder: Int, shape: ClassShape, fields: List<Declaration>) {
        for (field in fields) if (flow.isReachable) members.initialize(holder, shape.slot(field))
    }

    fun instanceOf(type: Declaration) {
        flow.start()
        function.returnValue(members.instanceOf(type))
    }

    fun enumEntries(flag: Int, type: Declaration, instances: Map<Declaration, Int>) = guarded(flag, type) {
        for ((entry, instance) in instances) {
            if (!flow.isReachable) return@guarded
            function.enterInstance(builder.objectAddress(instance))
            function.lowerStatement(context.initializer(entry))
        }
        if (flow.isReachable) program.storages.of(type).initializer?.let(members::ensure)
        if (flow.isReachable) program.storages.initializerOfCompanion(type)?.let(members::ensure)
    }

    private fun initialize(owner: Declaration?, fields: List<Declaration>) {
        val storage = if (owner == null) program.storages.of(source) else program.storages.of(owner)
        val holder = builder.objectAddress(storage.global)
        fields(holder, storage.shape, fields)
    }

    private inline fun guarded(flag: Int, owner: Declaration?, body: () -> Unit) {
        flow.start()
        val states = program.initializations
        val isOwned = flow.split(builder.call(states.enter, MirType.I1, builder.globalAddress(flag), states.typeOf(builder, owner)))
        val onFailure = flow.join()
        flow.handler = onFailure
        body()
        flow.handler = null
        if (flow.isReachable) program.initializations.complete(builder, flag)
        function.finish()
        if (onFailure.edges.isNotEmpty()) {
            flow.place(onFailure)
            flow.fail(program.initializations.fail, builder.globalAddress(flag))
        }
        flow.enterFalse(isOwned)
        function.finish()
    }
}
