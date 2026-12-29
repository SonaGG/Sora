package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class ProgramConstants(private val program: ProgramLowering, private val constructions: Constructions) {
    private val module = program.module
    private val functions = module.functions
    private val selectors = program.dispatch.all
    private val thunks = selectors.mapTo(HashSet()) { it.index }
    private val firsts = functions.runningFold(0) { total, function -> total + function.parameterTypes.size }
    private val parameters = Constants(firsts.last())
    private val fields = Constants(program.fields.count + 1)
    private var isUnseen = false

    fun run() {
        openParameters()
        readGlobals()
        do {
            parameters.isChanged = false
            fields.isChanged = false
            functions.forEachIndexed { index, function -> if (!function.isDeclaration && index !in thunks) scan(index, function) }
            for (selector in selectors) for (target in selector.targets.values) forward(selector.index, target)
        } while (parameters.isChanged || fields.isChanged)
        functions.forEachIndexed { index, function -> if (!function.isDeclaration && index !in thunks) rewrite(index, function) }
    }

    private fun openParameters() {
        val targets = selectors.flatMapTo(HashSet()) { it.targets.values }
        functions.forEachIndexed { index, function -> if (function.flags and OPEN != 0) open(index) }
        for (function in functions) for (instruction in 0..<function.heads.size) if (function.op(instruction) == MirOp.FUNCTION_ADDRESS) open(function.first[instruction])
        for (global in module.globals) for (relocation in global.relocations) {
            if (relocation.kind == RelocationKind.FUNCTION_32 && relocation.target !in targets) open(relocation.target)
        }
    }

    private fun open(function: Int) {
        for (parameter in firsts[function]..<firsts[function + 1]) parameters.spoil(parameter)
    }

    private fun readGlobals() {
        for (global in module.globals) {
            if (!global.isObject) continue
            val shape = global.relocations.firstOrNull { it.offset == 0 }?.let { program.fields.shape(it.target) } ?: continue
            val bytes = ByteBuffer.wrap(global.bytes).order(ByteOrder.LITTLE_ENDIAN)
            for (slot in shape.all) if (isScalar(slot.representation.type)) fields.add(slot.number, read(bytes, slot))
        }
    }

    private fun read(bytes: ByteBuffer, slot: FieldSlot): Long {
        val bits = when (slot.representation.size) {
            1 -> bytes.get(slot.offset).toLong()
            2 -> bytes.getShort(slot.offset).toLong()
            4 -> bytes.getInt(slot.offset).toLong()
            else -> bytes.getLong(slot.offset)
        }
        return ConstantFolder.normalize(slot.representation.type, bits)
    }

    private fun scan(index: Int, function: MirFunction) {
        for (instruction in 0..<function.heads.size) {
            when (function.op(instruction)) {
                MirOp.STORE -> store(index, function, instruction)
                MirOp.CALL, MirOp.INVOKE -> {
                    val callee = function.first[instruction]
                    if (functions[callee].isDeclaration) continue
                    repeat(function.third[instruction]) { position ->
                        val argument = function.extra[function.second[instruction] + position]
                        if (isScalar(function.type(argument))) note(parameters, firsts[callee] + position, index, function, argument)
                    }
                }
                else -> Unit
            }
        }
    }

    private fun store(index: Int, function: MirFunction, store: Int) {
        val address = function.first[store]
        if (function.op(address) != MirOp.OFFSET || function.third[address] == 0) return
        val value = function.second[store]
        if (isScalar(function.type(value))) note(fields, function.third[address], index, function, value)
    }

    private fun note(constants: Constants, target: Int, index: Int, function: MirFunction, value: Int) {
        isUnseen = false
        val known = evaluate(index, function, value, DEEPEST)
        if (known != null) constants.add(target, known) else if (!isUnseen) constants.spoil(target)
    }

    private fun forward(from: Int, to: Int) {
        for (position in functions[from].parameterTypes.indices) {
            val source = firsts[from] + position
            if (parameters.isUnseen(source)) continue
            parameters[source]?.let { parameters.add(firsts[to] + position, it) } ?: parameters.spoil(firsts[to] + position)
        }
    }

    private fun evaluate(index: Int, function: MirFunction, value: Int, depth: Int): Long? {
        if (depth == 0) return null
        val first = function.first[value]
        val type = function.type(value)
        return when (val op = function.op(value)) {
            MirOp.CONST -> ConstantFolder.normalize(type, first.toLong() and 0xFFFF_FFFFL or (function.second[value].toLong() shl Int.SIZE_BITS))
            MirOp.PARAM -> seen(parameters, firsts[index] + first)
            MirOp.LOAD -> if (isConstant(function, first)) seen(fields, function.third[first]) else null
            MirOp.TRUNC, MirOp.ZEXT, MirOp.SEXT, MirOp.SITOFP, MirOp.FPEXT, MirOp.FPTRUNC, MirOp.BITCAST ->
                evaluate(index, function, first, depth - 1)?.let { ConstantFolder.convert(op, function.type(first), type, it) }
            MirOp.ICMP -> compared(index, function, value, depth)
            MirOp.SELECT -> evaluate(index, function, first, depth - 1)?.let {
                evaluate(index, function, if (it != 0L) function.second[value] else function.third[value], depth - 1)
            }
            MirOp.PHI -> merged(index, function, value, depth)
            in MirOp.ADD..MirOp.FDIV -> {
                val left = evaluate(index, function, first, depth - 1) ?: return null
                val right = evaluate(index, function, function.second[value], depth - 1) ?: return null
                ConstantFolder.binary(op, type, left, right)
            }
            else -> null
        }
    }

    private fun compared(index: Int, function: MirFunction, value: Int, depth: Int): Long? {
        val left = function.first[value]
        if (!isScalar(function.type(left))) return null
        val first = evaluate(index, function, left, depth - 1) ?: return null
        val second = evaluate(index, function, function.second[value], depth - 1) ?: return null
        return if (ConstantFolder.compare(IntPredicate.entries[function.detail(value)], first, second)) 1 else 0
    }

    private fun merged(index: Int, function: MirFunction, phi: Int, depth: Int): Long? {
        var result: Long? = null
        function.forEachOperand(phi) { operand ->
            val known = evaluate(index, function, operand, depth - 1) ?: return null
            if (result != null && result != known) return null
            result = known
        }
        return result
    }

    private fun seen(constants: Constants, index: Int): Long? {
        if (constants.isUnseen(index)) isUnseen = true
        return constants[index]
    }

    private fun isConstant(function: MirFunction, address: Int): Boolean {
        if (function.op(address) != MirOp.OFFSET) return false
        val field = function.third[address]
        return field != 0 && constructions.stability(field) == Constructions.CONSTRUCTED && !constructions.isMissing(field)
    }

    private fun rewrite(index: Int, function: MirFunction) {
        for (instruction in 0..<function.heads.size) {
            if (!isScalar(function.type(instruction))) continue
            val value = when (function.op(instruction)) {
                MirOp.PARAM -> parameters[firsts[index] + function.first[instruction]]
                MirOp.LOAD -> if (isConstant(function, function.first[instruction])) fields[function.third[function.first[instruction]]] else null
                else -> null
            }
            if (value != null) function.replaceWithConstant(instruction, value)
        }
    }

    private fun isScalar(type: MirType): Boolean = type in MirType.I1..MirType.F64

    private companion object {
        const val DEEPEST = 12
        val OPEN = FunctionFlag.EXPORTED.mask or FunctionFlag.CALLBACK.mask
    }
}
