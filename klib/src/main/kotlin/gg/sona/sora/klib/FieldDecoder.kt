package gg.sona.sora.klib

internal class FieldDecoder(private val tree: IrTree, private val cursor: WireCursor) {
    fun decode(rule: Int, wire: Int, node: Int) {
        val slot = Rule.slot(rule)
        when (Rule.action(rule)) {
            Action.INT -> tree.set(node, slot, int(wire))
            Action.SYMBOL -> tree.set(node, slot, symbol(varint(wire)))
            Action.NAME_AND_TYPE -> nameAndType(node, varint(wire))
            Action.ENUM -> tree.set(node, slot, enumeration(rule, wire))
            Action.CONST -> const(rule, wire, node)
            Action.HASH -> hash(node, slot, varint(wire))
            Action.FIXED_HASH -> hash(node, slot, fixed(wire))
            Action.QUESTION_MARK -> tree.set(node, slot, nullability(varint(wire)))
            Action.TEXT -> text(wire, node, slot)
            Action.INTS, Action.SYMBOLS, Action.DELTAS -> integers(rule, wire, node)
            Action.GLOBAL_COORDINATES, Action.LOCAL_COORDINATES -> varint(wire)
            else -> error("Unexpected rule $rule")
        }
    }

    fun expect(wire: Int, expected: Int) {
        if (wire != expected) {
            throw MalformedKlibException("Wire type $wire at ${cursor.position} does not match the expected type $expected")
        }
    }

    fun varint(wire: Int): Long {
        expect(wire, WireType.VARINT)
        return cursor.varint()
    }

    fun int(wire: Int): Int {
        expect(wire, WireType.VARINT)
        return cursor.int()
    }

    fun hash(node: Int, slot: Int, value: Long) {
        tree.set(node, slot, value.toInt())
        tree.set(node, slot + 1, (value ushr Int.SIZE_BITS).toInt())
        tree.set(node, slot + 2, 1)
    }

    private fun fixed(wire: Int): Long {
        expect(wire, WireType.FIXED64)
        return cursor.fixed64()
    }

    private fun symbol(code: Long): Int {
        val kind = (code and SymbolReference.KIND_MASK.toLong()).toInt()
        val signature = code ushr SymbolReference.KIND_BITS
        if (kind >= SymbolReference.KIND_COUNT || signature >= SymbolReference.MAX_SIGNATURE) {
            throw MalformedKlibException("Invalid symbol $code at ${cursor.position}")
        }
        return code.toInt()
    }

    private fun nameAndType(node: Int, code: Long) {
        tree.set(node, Slot.NAME, Lattice.first(code))
        tree.set(node, Slot.TYPE, Lattice.second(code))
    }

    private fun nullability(questionMark: Long): Int =
        if (questionMark != 0L) Nullability.MARKED_NULLABLE.ordinal else Nullability.NOT_SPECIFIED.ordinal

    private fun enumeration(rule: Int, wire: Int): Int {
        val target = Rule.target(rule)
        val value = int(wire)
        val index = value - (target ushr Byte.SIZE_BITS)
        if (index < 0 || index >= target and 0xFF) throw MalformedKlibException("Unknown enumeration value $value at ${cursor.position}")
        return index
    }

    private fun const(rule: Int, wire: Int, node: Int) {
        val kind = Rule.target(rule)
        val value: Long = when (kind) {
            FLOAT -> {
                expect(wire, WireType.FIXED32)
                cursor.fixed32().toLong()
            }
            DOUBLE -> fixed(wire)
            LONG -> varint(wire)
            else -> int(wire).toLong()
        }
        tree.set(node, Slot.CONST_KIND, kind)
        tree.set(node, Slot.CONST_LOW, value.toInt())
        tree.set(node, Slot.CONST_HIGH, (value ushr Int.SIZE_BITS).toInt())
    }

    private fun text(wire: Int, node: Int, slot: Int) {
        expect(wire, WireType.LENGTH_DELIMITED)
        val length = cursor.length()
        val block = tree.reserve(1 + (length + Int.SIZE_BYTES - 1) / Int.SIZE_BYTES)
        tree.set(block, 0, length)
        var word = 0
        for (index in 0..<length) {
            val shift = index % Int.SIZE_BYTES * Byte.SIZE_BITS
            word = word or (cursor.byte() and 0xFF shl shift)
            if (shift == LAST_BYTE_SHIFT || index == length - 1) {
                tree.set(block, 1 + index / Int.SIZE_BYTES, word)
                word = 0
            }
        }
        tree.set(node, slot, block)
    }

    private fun integers(rule: Int, wire: Int, node: Int) {
        val action = Rule.action(rule)
        val block = tree.openBlock(node, Rule.slot(rule))
        if (wire == WireType.LENGTH_DELIMITED) {
            val length = cursor.length()
            val outerLimit = cursor.limit
            cursor.window(cursor.position, cursor.position + length)
            while (cursor.hasRemaining()) tree.push(block, element(action, block))
            cursor.window(cursor.position, outerLimit)
        } else {
            expect(wire, WireType.VARINT)
            tree.push(block, element(action, block))
        }
    }

    private fun element(action: Int, block: Int): Int = when (action) {
        Action.SYMBOLS -> symbol(cursor.varint())
        Action.DELTAS -> cursor.int() + lastElement(block)
        else -> cursor.int()
    }

    private fun lastElement(block: Int): Int {
        val count = tree.count(block)
        return if (count == 0) 0 else tree.element(block, count - 1)
    }

    private companion object {
        const val LAST_BYTE_SHIFT = 24
        val FLOAT = ConstKind.FLOAT.ordinal
        val DOUBLE = ConstKind.DOUBLE.ordinal
        val LONG = ConstKind.LONG.ordinal
    }
}
