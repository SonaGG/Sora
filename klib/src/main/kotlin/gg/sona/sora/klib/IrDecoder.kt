package gg.sona.sora.klib

import java.lang.foreign.MemorySegment

class IrDecoder(val tree: IrTree = IrTree()) {
    private val cursor = WireCursor()
    private val fields = FieldDecoder(tree, cursor)
    private var ownStart = UNDEFINED_OFFSET
    private var ownEnd = UNDEFINED_OFFSET
    internal var hasOldReferences = false
        private set

    init {
        Schemas.initialize()
    }

    internal fun decode(message: Message, segment: MemorySegment, start: Int, end: Int, parentStart: Int): Int {
        val mark = tree.size
        cursor.reset(segment, start, end)
        hasOldReferences = false
        try {
            return node(message.ordinal, parentStart, offsetOf(parentStart), offsetOf(parentStart), IrTree.NONE)
        } catch (failure: MalformedKlibException) {
            tree.truncate(mark)
            throw MalformedKlibException("Cannot decode $message at $start..$end: ${failure.message}", failure)
        } catch (failure: StackOverflowError) {
            tree.truncate(mark)
            throw MalformedKlibException("$message at $start..$end is nested too deeply for the stack of ${Thread.currentThread().name}", failure)
        }
    }

    private fun node(message: Int, parentStart: Int, start: Int, end: Int, type: Int): Int {
        val schema = Schemas[message]
        return if (schema.isUnion) {
            union(schema, parentStart, start, end, type)
        } else {
            record(schema, parentStart, start, end, type)
        }
    }

    private fun union(schema: Schema, parentStart: Int, start: Int, end: Int, type: Int): Int {
        var case = Action.UNKNOWN
        var caseWire = 0
        var caseStart = 0
        var caseEnd = 0
        var caseType = type
        var global = 0L
        var local = 0L
        var hasGlobal = false
        while (cursor.hasRemaining()) {
            val tag = cursor.tag()
            val wire = tag and WIRE_MASK
            val rule = schema.rule(tag ushr WIRE_BITS)
            when (Rule.action(rule)) {
                Action.CASE -> {
                    case = rule
                    caseWire = wire
                    caseStart = cursor.position
                    cursor.skip(wire)
                    caseEnd = cursor.position
                }
                Action.TYPE -> caseType = fields.int(wire)
                Action.LOCAL_COORDINATES -> local = fields.varint(wire)
                Action.GLOBAL_COORDINATES -> {
                    global = fields.varint(wire)
                    hasGlobal = true
                }
                else -> cursor.skip(wire)
            }
        }
        if (case == Action.UNKNOWN) return absent(schema, start, end)
        cursor.window(caseStart, caseEnd)
        val target = Rule.target(case)
        if (schema.hasType && caseType == IrTree.NONE && target != MISSING) throw MalformedKlibException("Expression has no type")
        if (schema.coordinates == Coordinates.INHERITED) return case(target, caseWire, parentStart, start, end, caseType)
        resolve(parentStart, hasGlobal, global, local)
        return case(target, caseWire, parentStart, ownStart, ownEnd, caseType)
    }

    private fun case(target: Int, wire: Int, parentStart: Int, start: Int, end: Int, type: Int): Int {
        if (wire == WireType.LENGTH_DELIMITED) {
            cursor.length()
            return node(target, parentStart, start, end, type)
        }
        if (target != SCOPE_LOCAL_SIGNATURE) throw MalformedKlibException("${Schemas[target].message} is not a message")
        val node = tree.allocate(Schemas[target].template)
        fields.hash(node, Slot.HASH_LOW, fields.varint(wire))
        return node
    }

    private fun absent(schema: Schema, start: Int, end: Int): Int {
        if (schema.absent == IrTree.NONE) throw MalformedKlibException("${schema.message} has no known kind")
        return place(tree.allocate(Schemas[schema.absent].template), start, end, IrTree.NONE)
    }

    private fun record(schema: Schema, parentStart: Int, start: Int, end: Int, type: Int): Int {
        val node = tree.allocate(schema.template)
        if (schema.isOldReference) hasOldReferences = true
        if (schema.coordinates == Coordinates.INHERITED) {
            place(node, start, end, type)
        } else {
            locate(schema, parentStart)
            place(node, ownStart, ownEnd, type)
        }
        decodeFields(schema, node, if (parentStart == NO_PARENT) NO_PARENT else tree[node, Slot.START_OFFSET])
        return node
    }

    private fun place(node: Int, start: Int, end: Int, type: Int): Int {
        tree.set(node, Slot.START_OFFSET, start)
        tree.set(node, Slot.END_OFFSET, end)
        tree.set(node, Slot.TYPE, type)
        return node
    }

    private fun decodeFields(schema: Schema, node: Int, parentStart: Int) {
        var seen = 0L
        while (cursor.hasRemaining()) {
            val tag = cursor.tag()
            val field = tag ushr WIRE_BITS
            val wire = tag and WIRE_MASK
            val rule = schema.rule(field)
            if (rule == Action.UNKNOWN) {
                cursor.skip(wire)
                continue
            }
            seen = seen or (1L shl field)
            when (Rule.action(rule)) {
                Action.CHILD -> tree.set(node, Rule.slot(rule), present(child(rule, wire, parentStart)))
                Action.CHILDREN -> tree.append(node, Rule.slot(rule), present(child(rule, wire, parentStart)))
                Action.OPTIONAL_CHILDREN -> tree.append(node, Rule.slot(rule), child(rule, wire, parentStart))
                Action.MERGE -> merge(rule, wire, node, parentStart)
                else -> fields.decode(rule, wire, node)
            }
        }
        schema.check(seen)
    }

    private fun child(rule: Int, wire: Int, parentStart: Int): Int {
        fields.expect(wire, WireType.LENGTH_DELIMITED)
        val length = cursor.length()
        val end = cursor.position + length
        val outerLimit = cursor.limit
        cursor.window(cursor.position, end)
        val offset = offsetOf(parentStart)
        val node = node(Rule.target(rule), parentStart, offset, offset, IrTree.NONE)
        cursor.window(end, outerLimit)
        return node
    }

    private fun merge(rule: Int, wire: Int, node: Int, parentStart: Int) {
        fields.expect(wire, WireType.LENGTH_DELIMITED)
        val length = cursor.length()
        val end = cursor.position + length
        val outerLimit = cursor.limit
        cursor.window(cursor.position, end)
        decodeFields(Schemas[Rule.target(rule)], node, parentStart)
        cursor.window(end, outerLimit)
    }

    private fun present(node: Int): Int {
        if (tree[node, Slot.KIND] == MISSING_KIND) throw MalformedKlibException("Required expression is missing")
        return node
    }

    private fun locate(schema: Schema, parentStart: Int) {
        val start = cursor.position
        val end = cursor.limit
        var current = schema
        while (current.coordinates == Coordinates.NESTED) current = enterBase(current)
        var global = 0L
        var local = 0L
        var hasGlobal = false
        while (cursor.hasRemaining()) {
            val tag = cursor.tag()
            val wire = tag and WIRE_MASK
            when (Rule.action(current.rule(tag ushr WIRE_BITS))) {
                Action.LOCAL_COORDINATES -> local = fields.varint(wire)
                Action.GLOBAL_COORDINATES -> {
                    global = fields.varint(wire)
                    hasGlobal = true
                }
                else -> cursor.skip(wire)
            }
        }
        resolve(parentStart, hasGlobal, global, local)
        cursor.window(start, end)
    }

    private fun enterBase(schema: Schema): Schema {
        while (cursor.hasRemaining()) {
            val tag = cursor.tag()
            if (tag ushr WIRE_BITS == Schemas.BASE_FIELD) {
                fields.expect(tag and WIRE_MASK, WireType.LENGTH_DELIMITED)
                val length = cursor.length()
                cursor.window(cursor.position, cursor.position + length)
                return Schemas[Rule.target(schema.rule(Schemas.BASE_FIELD))]
            }
            cursor.skip(tag and WIRE_MASK)
        }
        throw MalformedKlibException("${schema.message} has no base")
    }

    private fun resolve(parentStart: Int, hasGlobal: Boolean, global: Long, local: Long) {
        if (parentStart == NO_PARENT) {
            ownStart = UNDEFINED_OFFSET
            ownEnd = UNDEFINED_OFFSET
        } else {
            val code = if (hasGlobal) global else local
            val first = Lattice.first(code)
            ownStart = if (hasGlobal) first else Lattice.zigZag(first) + parentStart
            ownEnd = ownStart + Lattice.second(code)
        }
    }

    private fun offsetOf(parentStart: Int): Int = if (parentStart == NO_PARENT) UNDEFINED_OFFSET else parentStart

    companion object {
        const val UNDEFINED_OFFSET = -1
        internal const val NO_PARENT = Int.MIN_VALUE
        internal const val WIRE_BITS = 3
        internal const val WIRE_MASK = 7
        private val MISSING = Message.MISSING.ordinal
        private val MISSING_KIND = NodeKind.MISSING.ordinal
        private val SCOPE_LOCAL_SIGNATURE = Message.SCOPE_LOCAL_SIGNATURE.ordinal
    }
}
