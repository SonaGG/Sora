package gg.sona.sora.klib

internal class SchemaBuilder(val message: Message) {
    val rules = IntArray(MAX_FIELDS)
    var isUnion = false
        private set
    var absent = IrTree.NONE
        private set
    private val defaults = mutableListOf<Pair<Int, Int>>()
    private var width = Slot.TYPE + 1
    private var required = 0L
    private var requiresAny = false
    private var coordinates = Coordinates.INHERITED

    fun int(field: Int, slot: Int): Int = rule(field, Action.INT, slot)

    fun int(field: Int, slot: Int, default: Int): Int {
        default(slot, default)
        return int(field, slot)
    }

    fun default(slot: Int, value: Int) {
        defaults += slot to value
        width = maxOf(width, slot + 1)
    }

    fun symbol(field: Int, slot: Int): Int = rule(field, Action.SYMBOL, slot)

    fun symbols(field: Int, slot: Int): Int = rule(field, Action.SYMBOLS, slot)

    fun ints(field: Int, slot: Int): Int = rule(field, Action.INTS, slot)

    fun deltas(field: Int, slot: Int): Int = rule(field, Action.DELTAS, slot)

    fun text(field: Int, slot: Int): Int = rule(field, Action.TEXT, slot)

    fun enumeration(field: Int, slot: Int, first: Int, count: Int): Int =
        rule(field, Action.ENUM, slot, first shl Byte.SIZE_BITS or count)

    fun questionMark(field: Int): Int = rule(field, Action.QUESTION_MARK, Slot.NULLABILITY)

    fun nameAndType(field: Int): Int = rule(field, Action.NAME_AND_TYPE, Slot.NAME)

    fun hash(field: Int, action: Int = Action.HASH): Int {
        default(Slot.HAS_HASH, 0)
        return rule(field, action, Slot.HASH_LOW, width = 3)
    }

    fun const(field: Int, kind: ConstKind) {
        rule(field, Action.CONST, Slot.CONST_KIND, kind.ordinal, width = 3)
        requiresAny = true
    }

    fun child(field: Int, slot: Int, target: Message): Int = rule(field, Action.CHILD, slot, target.ordinal)

    fun children(field: Int, slot: Int, target: Message): Int = rule(field, Action.CHILDREN, slot, target.ordinal, width = 2)

    fun optionalChildren(field: Int, slot: Int, target: Message): Int =
        rule(field, Action.OPTIONAL_CHILDREN, slot, target.ordinal, width = 2)

    fun merge(field: Int, target: Message): Int = rule(field, Action.MERGE, 0, target.ordinal)

    fun case(field: Int, target: Message) {
        isUnion = true
        rule(field, Action.CASE, 0, target.ordinal)
    }

    fun absent(target: Message) {
        absent = target.ordinal
    }

    fun type(field: Int) = rule(field, Action.TYPE, Slot.TYPE)

    fun coordinates(global: Int, local: Int) {
        if (global != 0) rule(global, Action.GLOBAL_COORDINATES, 0)
        rule(local, Action.LOCAL_COORDINATES, 0)
        coordinates = Coordinates.OWN
    }

    fun base(target: Message) {
        require(merge(Schemas.BASE_FIELD, target))
        coordinates = Coordinates.NESTED
    }

    fun require(vararg fields: Int) {
        for (field in fields) required = required or (1L shl field)
    }

    fun build(resolve: (Int) -> SchemaBuilder): Schema {
        val merged = mutableListOf(this)
        var index = 0
        while (index < merged.size) {
            for (rule in merged[index++].rules) {
                if (Rule.action(rule) == Action.MERGE) merged += resolve(Rule.target(rule))
            }
        }
        val template = IntArray(merged.maxOf { it.width }) { IrTree.NONE }
        for (builder in merged) for ((slot, value) in builder.defaults) template[slot] = value
        message.kind?.let { template[Slot.KIND] = it.ordinal }
        return Schema(message, isUnion, coordinates, template, absent, rules, required, requiresAny)
    }

    private fun rule(field: Int, action: Int, slot: Int, target: Int = 0, width: Int = 1): Int {
        check(rules[field] == Action.UNKNOWN) { "$message defines field $field twice" }
        rules[field] = Rule.pack(action, slot, target)
        this.width = maxOf(this.width, slot + width)
        return field
    }

    private companion object {
        const val MAX_FIELDS = Long.SIZE_BITS
    }
}
