package gg.sona.sora.mir

class MirBuilder(private val function: MirFunction) {
    init {
        function.parameterTypes.forEachIndexed { index, type -> function.append(MirOp.PARAM, type, 0, index, 0, 0) }
    }

    fun parameter(index: Int): Int = index

    fun startBlock(): Int = function.blockStarts.add(function.heads.size)

    fun const(type: MirType, value: Long): Int =
        function.append(MirOp.CONST, type, 0, value.toInt(), (value ushr 32).toInt(), 0)

    fun constant(value: Int): Long? = when (function.op(value)) {
        MirOp.CONST -> function.first[value].toLong() and 0xFFFFFFFFL or (function.second[value].toLong() shl 32)
        MirOp.XOR -> constant(function.first[value])?.let { left -> constant(function.second[value])?.let { left xor it } }
        else -> null
    }

    fun nullRef(type: MirType = MirType.REF): Int = function.append(MirOp.NULL, type, 0, 0, 0, 0)

    fun globalAddress(global: Int): Int = function.append(MirOp.GLOBAL_ADDRESS, MirType.PTR, 0, global, 0, 0)

    fun functionAddress(callee: Int): Int = function.append(MirOp.FUNCTION_ADDRESS, MirType.PTR, 0, callee, 0, 0)

    fun binary(op: MirOp, left: Int, right: Int): Int = function.append(op, function.type(left), 0, left, right, 0)

    fun negate(value: Int): Int = function.append(MirOp.FNEG, function.type(value), 0, value, 0, 0)

    fun compare(predicate: IntPredicate, left: Int, right: Int): Int =
        function.append(MirOp.ICMP, MirType.I1, predicate.ordinal, left, right, 0)

    fun mark(comparison: Int, value: Int) = function.keepStable(comparison, value)

    fun compare(predicate: FloatPredicate, left: Int, right: Int): Int =
        function.append(MirOp.FCMP, MirType.I1, predicate.ordinal, left, right, 0)

    fun convert(op: MirOp, value: Int, target: MirType): Int = function.append(op, target, 0, value, 0, 0)

    fun offset(base: Int, bytes: Int, field: Int = 0): Int = function.append(MirOp.OFFSET, function.type(base), 0, base, bytes, field)

    fun index(base: Int, index: Int, scale: Int): Int =
        function.append(MirOp.INDEX, function.type(base), 0, base, index, scale)

    fun load(type: MirType, address: Int, alignment: Int, flags: Int = 0): Int =
        function.append(MirOp.LOAD, type, flags, address, alignment, 0)

    fun store(address: Int, value: Int, alignment: Int, flags: Int = 0): Int =
        function.append(MirOp.STORE, MirType.VOID, flags, address, value, alignment)

    fun atomicExchange(address: Int, value: Int): Int =
        function.append(MirOp.ATOMIC_EXCHANGE, function.type(value), 0, address, value, 0)

    fun atomicAdd(address: Int, value: Int, flags: Int = 0): Int =
        function.append(MirOp.ATOMIC_ADD, function.type(value), flags, address, value, 0)

    fun compareExchange(address: Int, expected: Int, value: Int): Int =
        function.append(MirOp.COMPARE_EXCHANGE, function.type(value), 0, address, expected, value)

    fun decode(compressed: Int): Int = function.append(MirOp.DECODE, MirType.REF, 0, compressed, 0, 0)

    fun encode(reference: Int): Int = function.append(MirOp.ENCODE, MirType.NARROW, 0, reference, 0, 0)

    fun select(condition: Int, whenTrue: Int, whenFalse: Int): Int =
        function.append(MirOp.SELECT, function.type(whenTrue), 0, condition, whenTrue, whenFalse)

    fun byValue(address: Int, size: Int, alignment: Int): Int = function.append(MirOp.BY_VALUE, MirType.PTR, 0, address, size, alignment)

    fun phi(type: MirType, incomingCount: Int): Int {
        val start = function.extra.size
        repeat(incomingCount * 2) { function.extra.add(0) }
        return function.append(MirOp.PHI, type, 0, start, incomingCount, 0)
    }

    fun setIncoming(phi: Int, index: Int, block: Int, value: Int) {
        val slot = function.first[phi] + index * 2
        function.extra[slot] = block
        function.extra[slot + 1] = value
    }

    fun call(callee: Int, returnType: MirType, vararg arguments: Int): Int =
        function.append(MirOp.CALL, returnType, 0, callee, addAll(arguments), arguments.size)

    fun callIndirect(target: Int, returnType: MirType, vararg arguments: Int): Int =
        function.append(MirOp.CALL_INDIRECT, returnType, 0, target, addAll(arguments), arguments.size)

    fun callForeign(target: Int, returnType: MirType, vararg arguments: Int): Int =
        function.append(MirOp.CALL_INDIRECT, returnType, FOREIGN_CALL, target, addAll(arguments), arguments.size)

    fun callVariadic(target: Int, fixedCount: Int, returnType: MirType, vararg arguments: Int): Int =
        function.append(MirOp.CALL_INDIRECT, returnType, FOREIGN_CALL or (fixedCount + 1 shl 1), target, addAll(arguments), arguments.size)

    fun invoke(callee: Int, returnType: MirType, vararg arguments: Int): Int =
        function.append(MirOp.INVOKE, returnType, 0, callee, addWithTargets(arguments), arguments.size)

    fun invokeIndirect(target: Int, returnType: MirType, vararg arguments: Int): Int =
        function.append(MirOp.INVOKE_INDIRECT, returnType, 0, target, addWithTargets(arguments), arguments.size)

    fun retargetInvoke(invoke: Int, isUnwind: Boolean, target: Int) {
        function.extra[function.second[invoke] + function.third[invoke] + if (isUnwind) 1 else 0] = target
    }

    fun branch(target: Int): Int = function.append(MirOp.BR, MirType.VOID, 0, target, 0, 0)

    fun branch(condition: Int, whenTrue: Int, whenFalse: Int): Int =
        function.append(MirOp.COND_BR, MirType.VOID, 0, condition, whenTrue, whenFalse)

    fun switch(value: Int, defaultBlock: Int, cases: IntArray, targets: IntArray): Int {
        val start = function.extra.add(defaultBlock)
        for (index in cases.indices) {
            function.extra.add(cases[index])
            function.extra.add(targets[index])
        }
        return function.append(MirOp.SWITCH, MirType.VOID, 0, value, start, cases.size)
    }

    fun thread(): Int = function.append(MirOp.THREAD, MirType.PTR, 0, 0, 0, 0)

    fun addressBits(pointer: Int): Int = function.append(MirOp.ADDRESS_BITS, MirType.I64, 0, pointer, 0, 0)

    fun typeWord(type: Int): Int = function.append(MirOp.TYPE_WORD, MirType.I64, 0, type, 0, 0)

    fun toPointer(address: Int): Int = function.append(MirOp.TO_POINTER, MirType.PTR, 0, address, 0, 0)

    fun toReference(address: Int, type: Int = MirFunction.NO_VALUE): Int = function.append(MirOp.TO_POINTER, MirType.REF, 0, address, type + 1, 0)

    fun objectAddress(global: Int): Int = function.append(MirOp.GLOBAL_ADDRESS, MirType.REF, 0, global, 0, 0)

    fun retarget(branch: Int, target: Int) {
        function.first[branch] = target
    }

    fun retarget(branch: Int, whenTrue: Boolean, target: Int) {
        if (whenTrue) function.second[branch] = target else function.third[branch] = target
    }

    fun limitIncoming(phi: Int, count: Int) {
        function.second[phi] = count
    }

    fun type(value: Int): MirType = function.type(value)

    fun isKnown(value: Int): Boolean = function.op(value) == MirOp.KNOWN && function.third[value] == 0

    fun calls(value: Int, callee: Int): Boolean = function.op(value).isCall && function.first[value] == callee

    fun constantOf(value: Int): Long? {
        if (function.op(value) != MirOp.CONST) return null
        return function.first[value].toLong() and UInt.MAX_VALUE.toLong() or (function.second[value].toLong() shl Int.SIZE_BITS)
    }

    val nextBlock: Int get() = function.blockStarts.size

    fun known(value: Int, type: Int, acceptsNull: Boolean): Int =
        function.append(MirOp.KNOWN, function.type(value), 0, value, type, if (acceptsNull) 1 else 0)

    fun suspend(): Int = function.append(MirOp.SUSPEND, MirType.REF, 0, 0, 0, 0)

    fun resume(result: Int, suspension: Int, isUnit: Boolean): Int =
        function.append(MirOp.RESUME, MirType.REF, if (isUnit) 1 else 0, result, suspension, 0)

    fun resumed(): Int = function.append(MirOp.RESUMED, MirType.I1, 0, 0, 0, 0)

    fun pack(parts: IntArray): Int = function.append(MirOp.PACK, MirType.TUPLE, 0, 0, addAll(parts), parts.size)

    fun extract(tuple: Int, index: Int, type: MirType): Int = function.append(MirOp.EXTRACT, type, 0, tuple, index, 0)

    fun ret(): Int = function.append(MirOp.RET, MirType.VOID, 0, -1, 0, 0)

    fun ret(value: Int): Int = function.append(MirOp.RET, MirType.VOID, 0, value, 0, 0)

    fun unreachable(): Int = function.append(MirOp.UNREACHABLE, MirType.VOID, 0, 0, 0, 0)

    private fun addWithTargets(arguments: IntArray): Int {
        val start = addAll(arguments)
        repeat(2) { function.extra.add(0) }
        return start
    }

    private fun addAll(values: IntArray): Int {
        val start = function.extra.size
        for (value in values) function.extra.add(value)
        return start
    }

    private companion object {
        const val FOREIGN_CALL = 1
    }
}
