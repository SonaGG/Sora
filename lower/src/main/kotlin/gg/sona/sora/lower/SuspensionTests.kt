package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class SuspensionTests(private val program: ProgramLowering) {
    private val tests = LinkedHashMap<Selector, Int>()
    private val known = HashMap<Int, Boolean>()

    fun of(selector: Selector): Int = tests.getOrPut(selector) {
        val signature = Signature(listOf(Representation.REFERENCE), Representation.BOOLEAN)
        val flags = FunctionFlag.MANAGED.mask or FunctionFlag.ALWAYS_INLINE.mask
        program.declare("suspends:${selector.declaration.name}", signature, flags).also {
            program.identify(it, selector.declaration.identity, selector.declaration.source.unit)
        }
    }

    fun complete(selectors: Collection<Selector>) {
        if (tests.isEmpty()) return
        val suspending = selectors.filter { it.declaration.isSuspend }
        val (plain, others) = suspending.flatMap { it.targets.entries }.partition { isPlain(it.value) }
        plain.mapTo(HashSet()) { it.key }.apply { others.forEach { remove(it.key) } }.forEach { it.neverSuspends = true }
        for ((selector, test) in tests) emit(selector, program.module.functions[test])
    }

    private fun emit(selector: Selector, test: MirFunction) {
        val builder = MirBuilder(test)
        builder.startBlock()
        val isMixed = selector.targets.keys.distinctBy { it.neverSuspends }.size > 1
        if (!isMixed) {
            val suspends = selector.targets.keys.any { !it.neverSuspends }
            builder.ret(builder.const(MirType.I1, if (suspends) 1 else 0))
            return
        }
        val type = HeapEmitter(builder, program.runtime).typeInfo(builder.parameter(0))
        val traits = builder.load(MirType.I8, builder.offset(type, ObjectLayout.TRAITS_OFFSET), 1, MemoryFlag.INVARIANT.mask)
        val bit = builder.binary(MirOp.AND, traits, builder.const(MirType.I8, ObjectLayout.NEVER_SUSPENDS.toLong()))
        builder.ret(builder.compare(IntPredicate.EQ, bit, builder.const(MirType.I8, 0)))
    }

    private fun isPlain(index: Int): Boolean = known[index] ?: run {
        known[index] = false
        val function = program.module.functions[index]
        val completion = function.parameterTypes.lastIndex
        val isPlain = !function.isDeclaration && (0..<function.heads.size).all { !uses(function, it, completion) || isForwarded(function, it, completion) }
        known[index] = isPlain
        isPlain
    }

    private fun uses(function: MirFunction, instruction: Int, value: Int): Boolean {
        var isUsed = false
        function.forEachOperand(instruction) { isUsed = isUsed || it == value }
        return isUsed
    }

    private fun isForwarded(function: MirFunction, instruction: Int, completion: Int): Boolean {
        val op = function.op(instruction)
        if (op != MirOp.CALL && op != MirOp.INVOKE) return false
        val last = function.third[instruction] - 1
        val isLast = (0..last).all { function.extra[function.second[instruction] + it] != completion || it == last }
        return isLast && isPlain(function.first[instruction])
    }
}
