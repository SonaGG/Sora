package gg.sona.sora.mir

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArgumentPromotionTest {
    private val module = MirModule("test")
    private val create = module.add(MirFunction("create", MirType.REF, emptyList(), 0))
    private val effect = module.add(MirFunction("effect", MirType.VOID, emptyList(), 0))
    private val receive = module.add(MirFunction("receive", MirType.VOID, listOf(MirType.REF), 0))
    private val barrier = module.add(MirFunction("barrier", MirType.VOID, listOf(MirType.REF), 0))
    private val facts = ListedFacts(setOf(LEFT, RIGHT, THIRD, FOURTH, FIFTH), create, barrier)

    @Test
    fun fieldsReplaceTheObject() {
        val target = present(reader { sum(it, LEFT, RIGHT) })
        val caller = caller(target)
        promote()
        assertEquals(listOf(MirType.I32, MirType.I32), types(target))
        val function = module.functions[caller]
        val call = calls(function, target).single()
        val arguments = List(function.third[call]) { function.extra[function.second[call] + it] }
        assertEquals(listOf(MirOp.LOAD, MirOp.LOAD), arguments.map(function::op))
        assertEquals(listOf(LEFT, RIGHT), arguments.map { function.third[function.first[it]] })
        assertTrue(arguments.all { function.third[it] == STABLE && it < call })
        assertEquals(0, count(module.functions[target], MirOp.LOAD))
    }

    @Test
    fun changingFieldsKeepTheObject() {
        val target = present(reader { sum(it, LEFT, CHANGING) })
        caller(target)
        promote()
        assertEquals(OBJECT, types(target))
    }

    @Test
    fun possiblyMissingObjectsAreReadOnlyWhereTheCalleeReadsFirst() {
        val late = reader {
            call(effect, MirType.VOID)
            sum(it, LEFT)
        }
        val first = reader {
            val value = sum(it, LEFT)
            call(effect, MirType.VOID)
            value
        }
        listOf(late, first).forEach(::caller)
        promote()
        assertEquals(OBJECT, types(late))
        assertEquals(listOf(MirType.I32), types(first))
    }

    @Test
    fun aFieldReadFirstOnlyProvesFieldsOfItsClass() {
        val related = conditional(LEFT, RIGHT)
        val unrelated = conditional(LEFT, THIRD)
        facts.together += setOf(LEFT, RIGHT)
        listOf(related, unrelated).forEach(::caller)
        promote()
        assertEquals(listOf(MirType.I32, MirType.I32), types(related))
        assertEquals(OBJECT, types(unrelated))
    }

    @Test
    fun callsWithoutEffectsMayComeBeforeTheFirstRead() {
        val getter = reader { sum(it, LEFT) }
        val direct = reader { binary(MirOp.ADD, call(plain(), MirType.I32), sum(it, LEFT)) }
        val through = reader { call(getter, MirType.I32, it).also { _ -> call(effect, MirType.VOID) } }
        val endless = reader { binary(MirOp.ADD, call(endless(), MirType.I32), sum(it, LEFT)) }
        listOf(direct, through, endless).forEach(::caller)
        promote()
        assertEquals(listOf(MirType.I32), types(direct))
        assertEquals(listOf(MirType.I32), types(through))
        assertEquals(OBJECT, types(endless))
    }

    @Test
    fun tinyFunctionsAreLeftToTheInliner() {
        val function = MirFunction("tiny", MirType.I32, OBJECT, FunctionFlag.MANAGED.mask)
        val builder = MirBuilder(function)
        builder.startBlock()
        builder.ret(builder.sum(0, LEFT))
        val target = present(add(function))
        caller(target)
        promote()
        assertEquals(OBJECT, types(target))
    }

    @Test
    fun usesOfTheObjectItselfKeepIt() {
        val compared = present(reader { convert(MirOp.ZEXT, compare(IntPredicate.EQ, it, nullRef()), MirType.I32) })
        val passed = present(reader { sum(it, LEFT).also { _ -> call(receive, MirType.VOID, it) } })
        val stored = present(reader { sum(it, LEFT).also { _ -> store(globalAddress(0), it, 8) } })
        val written = present(reader { sum(it, LEFT).also { value -> store(offset(it, 8, LEFT), value, 4) } })
        val inspected = present(reader { binary(MirOp.ADD, sum(it, LEFT), load(MirType.I32, it, 4)) })
        module.add(MirGlobal("slot", ByteArray(8), 8, isConstant = false, isExported = false))
        val targets = listOf(compared, passed, stored, written, inspected)
        targets.forEach(::caller)
        promote()
        for (target in targets) assertEquals(OBJECT, types(target))
    }

    @Test
    fun functionsCalledFromElsewhereKeepTheirSignature() {
        val referenced = present(reader { sum(it, LEFT) })
        val dispatched = present(reader { sum(it, LEFT) })
        val exported = present(reader(FunctionFlag.EXPORTED.mask) { sum(it, LEFT) })
        listOf(referenced, dispatched, exported).forEach(::caller)
        define(MirType.PTR) { functionAddress(referenced) }
        module.add(MirGlobal("table", ByteArray(4), 4, isConstant = true, isExported = false, listOf(Relocation(0, dispatched, RelocationKind.FUNCTION_32))))
        promote()
        for (target in listOf(referenced, dispatched, exported)) assertEquals(OBJECT, types(target))
    }

    @Test
    fun forwardedObjectsArePromotedTogether() {
        val inner = present(reader { sum(it, RIGHT) })
        val outer = present(reader { binary(MirOp.ADD, sum(it, LEFT), call(inner, MirType.I32, it)) })
        caller(outer)
        promote()
        assertEquals(listOf(MirType.I32), types(inner))
        assertEquals(listOf(MirType.I32, MirType.I32), types(outer))
        val function = module.functions[outer]
        assertEquals(1, function.extra[function.second[calls(function, inner).single()]])
    }

    @Test
    fun anObjectKeptByACalleeIsKeptByItsCallers() {
        val inner = present(reader { sum(it, RIGHT).also { _ -> call(receive, MirType.VOID, it) } })
        val outer = present(reader { binary(MirOp.ADD, sum(it, LEFT), call(inner, MirType.I32, it)) })
        caller(outer)
        promote()
        assertEquals(listOf(OBJECT, OBJECT), listOf(inner, outer).map(::types))
    }

    @Test
    fun recursiveFunctionsPassTheFieldsOn() {
        val index = module.functions.size
        val target = present(reader { binary(MirOp.ADD, sum(it, LEFT), call(index, MirType.I32, it)) })
        assertEquals(index, target)
        caller(target)
        promote()
        assertEquals(listOf(MirType.I32), types(target))
        val function = module.functions[target]
        assertEquals(0, function.extra[function.second[calls(function, target).single()]])
    }

    @Test
    fun branchesThatNeverRunAskForNothing() {
        val target = present(branching(LEFT, THIRD) { const(MirType.I1, 0) })
        caller(target)
        promote()
        assertEquals(listOf(MirType.I32), types(target))
    }

    @Test
    fun objectsThatStayOnTheHeapArePassedWhole() {
        val target = present(reader { sum(it, LEFT) })
        define(MirType.I32) {
            val value = call(create, MirType.REF)
            call(receive, MirType.VOID, value)
            call(target, MirType.I32, value)
        }
        promote()
        assertEquals(OBJECT, types(target))
    }

    @Test
    fun manyFieldsAndReferencesArePassedAsTheObject() {
        val many = present(reader { sum(it, LEFT, RIGHT, THIRD, FOURTH, FIFTH) })
        val reference = present(
            reader {
                call(receive, MirType.VOID, decode(load(MirType.NARROW, offset(it, 8, LEFT), 4)))
                sum(it, RIGHT)
            },
        )
        listOf(many, reference).forEach(::caller)
        promote()
        assertEquals(listOf(OBJECT, OBJECT), listOf(many, reference).map(::types))
    }

    private fun promote() = ArgumentPromotion(module, facts).run()

    private fun types(function: Int): List<MirType> = module.functions[function].parameterTypes

    private fun calls(function: MirFunction, callee: Int): List<Int> =
        (0..<function.heads.size).filter { function.op(it) == MirOp.CALL && function.first[it] == callee }

    private fun count(function: MirFunction, op: MirOp): Int = (0..<function.heads.size).count { function.op(it) == op }

    private fun present(function: Int): Int = function.also { facts.present += it to 0 }

    private fun caller(target: Int): Int = define(MirType.I32) {
        val value = call(create, MirType.REF)
        store(offset(value, 8, LEFT), const(MirType.I32, 1), 4)
        call(target, MirType.I32, value)
    }

    private fun plain(): Int = define(MirType.I32) { const(MirType.I32, 1) }

    private fun endless(): Int {
        val function = MirFunction("endless", MirType.I32, emptyList(), FunctionFlag.MANAGED.mask)
        val builder = MirBuilder(function)
        builder.startBlock()
        builder.branch(1)
        builder.startBlock()
        builder.branch(1)
        return add(function)
    }

    private fun conditional(first: Int, second: Int): Int = branching(first, second) { compare(IntPredicate.EQ, sum(parameter(0), first), const(MirType.I32, 0)) }

    private fun branching(first: Int, second: Int, condition: MirBuilder.() -> Int): Int {
        val function = MirFunction("branching", MirType.I32, OBJECT, FunctionFlag.MANAGED.mask)
        val builder = MirBuilder(function)
        builder.startBlock()
        builder.pad()
        builder.branch(builder.condition(), 1, 2)
        builder.startBlock()
        builder.ret(builder.sum(builder.parameter(0), second))
        builder.startBlock()
        builder.ret(builder.sum(builder.parameter(0), first))
        return add(function)
    }

    private fun reader(flags: Int = 0, body: MirBuilder.(Int) -> Int): Int = define(MirType.I32, OBJECT, flags) { body(parameter(0)) }

    private fun define(result: MirType, parameters: List<MirType> = emptyList(), flags: Int = 0, body: MirBuilder.() -> Int): Int {
        val function = MirFunction("function", result, parameters, FunctionFlag.MANAGED.mask or flags)
        val builder = MirBuilder(function)
        builder.startBlock()
        builder.pad()
        builder.ret(builder.body())
        return add(function)
    }

    private fun add(function: MirFunction): Int {
        for (index in 0..<function.heads.size) if (function.op(index) == MirOp.LOAD) function.keepStable(index, STABLE)
        return module.add(function)
    }

    private fun MirBuilder.pad() = repeat(PADDING) { const(MirType.I32, 0) }

    private fun MirBuilder.sum(value: Int, vararg fields: Int): Int = fields
        .map { field -> load(MirType.I32, offset(value, 4 + field * 4, field), 4) }
        .reduce { total, next -> binary(MirOp.ADD, total, next) }

    private companion object {
        const val LEFT = 1
        const val RIGHT = 2
        const val THIRD = 3
        const val FOURTH = 4
        const val FIFTH = 5
        const val CHANGING = 6
        const val STABLE = 1
        const val PADDING = 12
        val OBJECT = listOf(MirType.REF)
    }
}
