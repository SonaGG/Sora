package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class CoroutineTable(private val program: ProgramLowering) {
    private val base by lazy { program.resolver.classNamed("kotlin.coroutines.native.internal", "BaseContinuationImpl") }
    private val type by lazy { program.resolver.classNamed("kotlin.coroutines.native.internal", "ContinuationImpl") }
    private val invokeSuspend by lazy { base.functions.first { it.simpleName == "invokeSuspend" } }

    val contextReader by lazy {
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.PURE.mask or FunctionFlag.CONTEXT.mask
        val getter = program.dispatch.selector(context)
        program.declare("context:continuation", getter.signature, flags).also {
            program.identify(it, "context:continuation")
            val builder = MirBuilder(program.module.functions[it])
            builder.startBlock()
            builder.ret(builder.call(getter.index, MirType.REF, builder.parameter(0)))
        }
    }

    val context: Declaration by lazy {
        program.resolver.classNamed("kotlin.coroutines", "Continuation").functions.first { it.simpleName == "<get-context>" }
    }

    val throwOnFailure: Declaration by lazy { program.resolver.topLevelFunction("kotlin", "throwOnFailure@kotlin.Result<*>(){}") }

    val suspendUnintercepted: Declaration by lazy {
        val mangled = "suspendCoroutineUninterceptedOrReturn(kotlin.Function1<kotlin.coroutines.Continuation<0:0>,kotlin.Any?>){0\u00A7<kotlin.Any?>}"
        program.resolver.topLevelFunction("kotlin.native.internal", mangled)
    }

    private val suspended: Int by lazy {
        val singletons = program.resolver.classNamed("kotlin.coroutines.intrinsics", "CoroutineSingletons")
        val entry = singletons.members.first { it.kind == NodeKind.ENUM_ENTRY && it.simpleName == "COROUTINE_SUSPENDED" }
        program.storages.ofEnum(singletons).instance(entry)
    }

    fun lower(body: MirFunction, function: Int) {
        val completion = body.parameterTypes.lastIndex
        val path = if (program.delaysFrames) SuspendingPath(body, completion) else null
        if (path == null || !path.isWorthSeparating) return split(body, function)
        val separator = PathSeparator(path, completion)
        val separated = separator.separated("suspend:${body.name}")
        separated.origin = body.origin
        separated.identity = Identity.of(body.identity, "suspend")
        val shell = MirFunction(separated.name, separated.returnType, separated.parameterTypes, body.flags or FunctionFlag.NO_INLINE.mask)
        shell.origin = separated.origin
        shell.identity = separated.identity
        val index = program.module.add(shell)
        separator.emitDirect(program.module.functions[function], index)
        split(separated, index)
    }

    private fun split(body: MirFunction, function: Int) {
        val target = program.module.functions[function]
        val completion = body.parameterTypes.lastIndex
        val analysis = CoroutineAnalysis(body, completion, program.classes.unitObject)
        val ramp = RampEmitter(analysis, target, program.runtime, completion, suspended, if (program.delaysFrames) program.dispatch else null)
        if (analysis.suspensions.isEmpty()) return ramp.emit(null, NO_FUNCTION)
        val signature = program.signature(invokeSuspend)
        val resume = program.declare("resume:${body.name}", signature, FunctionFlag.MANAGED.mask or FunctionFlag.NO_INLINE.mask)
        program.module.functions[resume].origin = target.origin
        program.module.functions[resume].identity = target.identity
        val frame = frame(analysis, resume, signature)
        ramp.emit(frame, resume)
        ResumeEmitter(analysis, program.module.functions[resume], program.runtime, completion, suspended, frame).emit()
    }

    private fun frame(analysis: CoroutineAnalysis, resume: Int, signature: Signature): CoroutineFrame {
        val name = "frame:${analysis.body.origin}:${analysis.body.name}:${analysis.body.identity}"
        val label = if (analysis.suspensions.size > 1) listOf(CoroutineFrame.LABEL as Any to Representation.INT) else emptyList()
        val shape = ClassShape(name, program.shapes.of(type), label + analysis.slots.map { it to it.representation }, program.fields)
        val closure = Closure(listOf(invokeSuspend), resume, signature, shape, 0, emptyList(), emptyList())
        val info = program.classes.frame(name, type, closure)
        val completion = program.shapes.of(base).own.single()
        val context = program.shapes.of(type).slot(type.fields.first { it.simpleName == "_context" })
        return CoroutineFrame(info, shape, completion, context, contextReader, analysis)
    }

    private companion object {
        const val NO_FUNCTION = -1
    }
}
