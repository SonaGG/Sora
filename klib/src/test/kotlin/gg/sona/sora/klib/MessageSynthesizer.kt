package gg.sona.sora.klib

internal object MessageSynthesizer {
    private const val MAX_DEPTH = 3
    private const val CODE = 5L

    fun covering(message: Message): List<ByteArray> {
        val schema = Schemas[message]
        if (!schema.isUnion) return listOf(create(message, 0))
        val cases = (1..<Long.SIZE_BITS).filter { Rule.action(schema.rule(it)) == Action.CASE }
        return cases.map { union(schema, it, 0) }
    }

    fun create(message: Message, depth: Int): ByteArray {
        val schema = Schemas[message]
        if (schema.isUnion) return union(schema, simplestCase(message), depth)
        return WireWriter.message {
            for (field in 1..<Long.SIZE_BITS) {
                val rule = schema.rule(field)
                if (rule != Action.UNKNOWN && isWanted(rule, depth)) write(field, rule, depth)
            }
        }
    }

    private fun simplestCase(message: Message): Int = when (message) {
        Message.EXPRESSION -> 6
        Message.LEGACY_OPERATION -> 16
        Message.STATEMENT -> 3
        Message.TYPE -> 5
        Message.DECLARATION -> 9
        else -> 1
    }

    private fun isWanted(rule: Int, depth: Int): Boolean =
        Rule.action(rule) !in listOf(Action.CHILDREN, Action.OPTIONAL_CHILDREN) || depth < MAX_DEPTH

    private fun union(schema: Schema, case: Int, depth: Int): ByteArray = WireWriter.message {
        for (field in 1..<Long.SIZE_BITS) {
            val rule = schema.rule(field)
            if (field == case || rule != Action.UNKNOWN && Rule.action(rule) != Action.CASE) write(field, rule, depth)
        }
    }

    private fun WireWriter.write(field: Int, rule: Int, depth: Int) {
        val target = Rule.target(rule)
        when (Rule.action(rule)) {
            Action.GLOBAL_COORDINATES -> Unit
            Action.LOCAL_COORDINATES -> field(field, WireWriter.localCoordinates(1, 2))
            Action.ENUM -> field(field, (target ushr 8) + 1L)
            Action.CONST -> if (target == ConstKind.INT.ordinal) field(field, CODE)
            Action.FIXED_HASH -> fixed64(field, CODE)
            Action.TEXT -> field(field, "file.kt".encodeToByteArray())
            Action.INTS, Action.SYMBOLS, Action.DELTAS -> packed(field, CODE, CODE)
            Action.CASE -> {
                if (target == Message.SCOPE_LOCAL_SIGNATURE.ordinal) field(field, CODE)
                else field(field, create(Message.entries[target], depth + 1))
            }
            Action.CHILD, Action.CHILDREN, Action.OPTIONAL_CHILDREN, Action.MERGE ->
                field(field, create(Message.entries[target], depth + 1))
            else -> field(field, CODE)
        }
    }
}
