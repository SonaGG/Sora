package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.FloatPredicate
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class StaticEvaluator(
    private val program: ProgramLowering,
    private val memory: EvaluatedMemory,
    private val calls: EvaluatedCalls,
    private val targets: Map<Int, Map<Int, Int>>,
) {
    private val functions = program.module.functions
    private var steps = 0
    private var depth = 0

    fun run(index: Int, arguments: List<EvaluatedValue>): EvaluatedValue {
        val function = functions[index]
        if (function.isDeclaration) throw EvaluationFailure("calls ${function.name}")
        if (++depth > DEEPEST) throw EvaluationFailure("calls too deeply")
        val values = arrayOfNulls<EvaluatedValue>(function.heads.size)
        arguments.forEachIndexed { position, value -> values[position] = value }
        var previous = NONE
        var block = 0
        while (true) {
            var instruction = enter(function, values, previous, block)
            while (!function.op(instruction).isTerminator) {
                count()
                values[instruction] = evaluate(function, values, instruction)
                instruction++
            }
            count()
            if (function.op(instruction) == MirOp.RET) {
                depth--
                return if (function.first[instruction] == MirFunction.NO_VALUE) EvaluatedValue.ZERO else value(values, function.first[instruction])
            }
            previous = block
            block = leave(function, values, instruction)
        }
    }

    private fun count() {
        if (++steps > LONGEST) throw EvaluationFailure("runs too long")
    }

    private fun enter(function: MirFunction, values: Array<EvaluatedValue?>, previous: Int, block: Int): Int {
        val start = function.blockStarts[block]
        var end = start
        while (function.op(end) == MirOp.PHI) end++
        val incoming = (start..<end).map { phi ->
            val slot = (0..<function.second[phi]).first { function.extra[function.first[phi] + it * 2] == previous }
            value(values, function.extra[function.first[phi] + slot * 2 + 1])
        }
        incoming.forEachIndexed { position, value -> values[start + position] = value }
        return end
    }

    private fun leave(function: MirFunction, values: Array<EvaluatedValue?>, instruction: Int): Int {
        val first = function.first[instruction]
        val second = function.second[instruction]
        return when (function.op(instruction)) {
            MirOp.BR -> first
            MirOp.COND_BR -> if (number(values, first) != 0L) second else function.third[instruction]
            MirOp.SWITCH -> {
                val value = number(values, first)
                val match = (0..<function.third[instruction]).firstOrNull { function.extra[second + 1 + it * 2].toLong() == value }
                function.extra[if (match == null) second else second + 2 + match * 2]
            }
            MirOp.INVOKE -> {
                values[instruction] = call(function, values, instruction)
                function.extra[second + function.third[instruction]]
            }
            else -> throw EvaluationFailure("reaches ${function.op(instruction)} in ${function.name}")
        }
    }

    private fun evaluate(function: MirFunction, values: Array<EvaluatedValue?>, instruction: Int): EvaluatedValue {
        val first = function.first[instruction]
        val second = function.second[instruction]
        val type = function.type(instruction)
        return when (val op = function.op(instruction)) {
            MirOp.CONST -> EvaluatedValue(ConstantFolder.normalize(type, first.toLong() and 0xFFFF_FFFFL or (second.toLong() shl Int.SIZE_BITS)))
            MirOp.NULL -> EvaluatedValue.ZERO
            MirOp.GLOBAL_ADDRESS -> EvaluatedValue(0, memory.of(first))
            MirOp.FUNCTION_ADDRESS -> EvaluatedValue(0, function = first)
            MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.TO_POINTER -> value(values, first)
            MirOp.OFFSET -> value(values, first).moved(second.toLong())
            MirOp.INDEX -> value(values, first).moved(number(values, second) * function.third[instruction])
            MirOp.LOAD -> calls.state(value(values, first)) ?: memory.load(value(values, first), type, calls.current)
            MirOp.STORE -> {
                memory.store(value(values, first), value(values, second), function.type(second), calls.current)
                EvaluatedValue.ZERO
            }
            MirOp.SELECT -> value(values, if (number(values, first) != 0L) second else function.third[instruction])
            MirOp.ICMP -> compared(function, values, instruction)
            MirOp.FCMP -> EvaluatedValue.of(compared(FloatPredicate.entries[function.detail(instruction)], real(function, values, first), real(function, values, second)))
            MirOp.TRUNC, MirOp.ZEXT, MirOp.SEXT, MirOp.SITOFP, MirOp.UITOFP, MirOp.FPTOSI, MirOp.FPEXT, MirOp.FPTRUNC, MirOp.BITCAST ->
                folded(ConstantFolder.convert(op, function.type(first), type, number(values, first)), op)
            MirOp.FNEG -> EvaluatedValue(ConstantFolder.normalize(type, number(values, first) xor if (type == MirType.F32) 1L shl 31 else Long.MIN_VALUE))
            MirOp.CALL -> call(function, values, instruction)
            MirOp.PACK -> EvaluatedValue(0, parts = List(function.third[instruction]) { value(values, function.extra[second + it]) })
            MirOp.EXTRACT -> value(values, first).parts[second]
            in MirOp.ADD..MirOp.FREM -> folded(ConstantFolder.binary(op, type, number(values, first), number(values, second)), op)
            else -> throw EvaluationFailure("contains $op in ${function.name}")
        }
    }

    private fun folded(value: Long?, op: MirOp): EvaluatedValue = EvaluatedValue(value ?: throw EvaluationFailure("can not fold $op"))

    private fun compared(function: MirFunction, values: Array<EvaluatedValue?>, instruction: Int): EvaluatedValue {
        val left = value(values, function.first[instruction])
        val right = value(values, function.second[instruction])
        val predicate = IntPredicate.entries[function.detail(instruction)]
        if (left.isNumber && right.isNumber) return EvaluatedValue.of(ConstantFolder.compare(predicate, left.bits, right.bits))
        val isSame = left.target === right.target && left.function == right.function && left.bits == right.bits
        return when (predicate) {
            IntPredicate.EQ -> EvaluatedValue.of(isSame)
            IntPredicate.NE -> EvaluatedValue.of(!isSame)
            else -> throw EvaluationFailure("orders addresses")
        }
    }

    private fun compared(predicate: FloatPredicate, left: Double, right: Double): Boolean = when (predicate) {
        FloatPredicate.OEQ -> left == right
        FloatPredicate.UNE -> left != right
        FloatPredicate.OLT -> left < right
        FloatPredicate.OLE -> left <= right
        FloatPredicate.OGT -> left > right
        FloatPredicate.OGE -> left >= right
    }

    private fun real(function: MirFunction, values: Array<EvaluatedValue?>, value: Int): Double {
        val bits = number(values, value)
        return if (function.type(value) == MirType.F32) Float.fromBits(bits.toInt()).toDouble() else Double.fromBits(bits)
    }

    private fun call(function: MirFunction, values: Array<EvaluatedValue?>, instruction: Int): EvaluatedValue {
        val callee = function.first[instruction]
        val arguments = List(function.third[instruction]) { value(values, function.extra[function.second[instruction] + it]) }
        calls.builtIn(callee, arguments)?.let { return it }
        val methods = targets[callee] ?: return run(callee, arguments)
        val receiver = arguments.first().target?.type
        return run(methods[receiver] ?: throw EvaluationFailure("calls ${functions[callee].name}"), arguments)
    }

    private fun value(values: Array<EvaluatedValue?>, index: Int): EvaluatedValue = values[index] ?: throw EvaluationFailure("reads a missing value")

    private fun number(values: Array<EvaluatedValue?>, index: Int): Long {
        val value = value(values, index)
        if (!value.isNumber) throw EvaluationFailure("calculates with an address")
        return value.bits
    }

    private companion object {
        const val NONE = -1
        const val LONGEST = 100_000
        const val DEEPEST = 64
    }
}
