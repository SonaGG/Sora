package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.mir.MirType

internal class TestLowering(
    context: LoweringContext,
    private val function: FunctionLowering,
    private val calls: CallLowering,
    private val members: MemberLowering,
) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun register(suites: List<TestSuite>) {
        flow.start()
        suites.forEach(::register)
        function.returnValue(Flow.NONE)
    }

    private fun register(suite: TestSuite) {
        val type = program.resolver.classNamed(PACKAGE, "TopLevelSuite")
        val base = checkNotNull(program.resolver.superclass(type))
        val instance = create(type, builder.objectAddress(program.string(suite.name)))
        if (suite.isIgnored) {
            val ignored = program.shapes.of(base).slot(base.fields.first { it.simpleName == "ignored" })
            members.store(instance, ignored, builder.const(MirType.I1, 1))
        }
        val hooks = suite.all(TestRole.BEFORE_TEST) to suite.all(TestRole.AFTER_TEST)
        val addTest = base.functions.first { it.simpleName == "registerTestCase" && it.regularParameterCount == TEST_PARAMETERS }
        for (test in suite.all(TestRole.TEST)) {
            val body = program.tests.closure(suite, test) { tests.run(test, hooks.first, hooks.second) }
            val name = builder.objectAddress(program.string(test.function.simpleName))
            call(addTest, instance, name, builder.objectAddress(body), builder.const(MirType.I1, if (test.isIgnored) 1 else 0))
        }
        val addHook = type.functions.first { it.simpleName == "registerFunction" }
        for (hook in suite.all(TestRole.BEFORE_CLASS) + suite.all(TestRole.AFTER_CLASS)) {
            val body = program.tests.closure(suite, hook) { tests.runHook(hook) }
            call(addHook, instance, kind(checkNotNull(hook.role.hook)), builder.objectAddress(body))
        }
    }

    private fun kind(name: String): Int {
        val type = program.resolver.classNamed(PACKAGE, "TestFunctionKind")
        val storage = program.storages.ofEnum(type)
        storage.initializer?.let(members::ensure)
        return builder.objectAddress(storage.instance(type.members.first { it.kind == NodeKind.ENUM_ENTRY && it.simpleName == name }))
    }

    fun runHook(hook: TestFunction) {
        flow.start()
        invoke(hook, receiver(hook.receiver))
        function.returnValue(Flow.NONE)
    }

    fun run(test: TestFunction, before: List<TestFunction>, after: List<TestFunction>) {
        flow.start()
        val onCreation = protect(after)
        val receiver = receiver(test.receiver)
        val onFailure = protect(after)
        (before + test).forEach { invoke(it, receiver) }
        flow.handler = null
        after.forEach { invoke(it, receiver) }
        function.returnValue(Flow.NONE)
        recover(onCreation, after) { receiver(test.receiver) }
        recover(onFailure, after) { receiver }
    }

    private fun protect(after: List<TestFunction>): Join? = (if (after.isEmpty()) null else flow.join()).also { flow.handler = it }

    private inline fun recover(join: Join?, after: List<TestFunction>, receiver: () -> Int) {
        if (join == null || join.edges.isEmpty()) return
        flow.place(join)
        val exception = heap.exception()
        val instance = receiver()
        after.forEach { invoke(it, instance) }
        flow.fail(program.runtime.throwException, exception)
    }

    private fun receiver(type: Declaration?): Int = when (type?.classFlags?.kind) {
        null -> Flow.NONE
        ClassKind.OBJECT, ClassKind.COMPANION_OBJECT -> members.instanceOf(type)
        else -> create(type)
    }

    private fun create(type: Declaration, vararg arguments: Int): Int {
        if (program.types.isUnboxed(type)) throw UnsupportedFeatureException("Tests in the value class ${type.name}")
        val info = program.classes.of(type)
        val instance = heap.allocate(info.typeInfo, info.layout)
        call(type.members.first { it.kind == NodeKind.CONSTRUCTOR && it.parameters.size == arguments.size }, instance, *arguments)
        return instance
    }

    private fun invoke(test: TestFunction, receiver: Int) = if (receiver == Flow.NONE) call(test.function) else call(test.function, receiver)

    private fun call(callee: Declaration, vararg arguments: Int) {
        calls.invoke(program.function(callee), program.signature(callee), arguments)
    }

    private companion object {
        const val PACKAGE = "kotlin.native.internal.test"
        const val TEST_PARAMETERS = 3
    }
}
