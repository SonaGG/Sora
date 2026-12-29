package gg.sona.sora.fuzz.generate

class NumberExpressions(private val program: Program, private val expressions: Expressions) {
    private val choices = program.choices

    fun of(kind: Kind, scope: Scope, depth: Int): String {
        val operand = { expressions.of(Type(kind), scope, depth - 1) }
        return when (choices.next(12)) {
            0, 1, 2 -> narrowed(kind, "(${operand()} ${choices.pick(ARITHMETIC)} ${operand()})")
            3 -> narrowed(kind, "(${operand()} ${choices.pick(DIVISION)} ${operand()})")
            4, 5 -> if (kind in BITS) bits(kind, scope, depth) else narrowed(kind, "(${operand()} - ${operand()})")
            6, 7 -> converted(kind, scope, depth)
            8 -> "${choices.pick(EXTREMES)}(${operand()}, ${operand()})"
            9 -> step(kind, scope) ?: operand()
            10 -> function(kind, scope, depth)
            else -> if (kind == Kind.INT) measured(scope, depth) else converted(kind, scope, depth)
        }
    }

    fun character(scope: Scope, depth: Int): String = when (choices.next(4)) {
        0 -> "(${of(Type(Kind.CHAR), scope, depth)} + small(${of(Type.INT, scope, depth)}))"
        1 -> "small(${of(Type.INT, scope, depth)}).toString().first()"
        2 -> "((${of(Type.INT, scope, depth)}) and 0x7fff).toChar()"
        else -> "charAt(${of(Type.STRING, scope, depth)}, ${of(Type.INT, scope, depth)})"
    }

    fun condition(scope: Scope, depth: Int): String = when (choices.next(9)) {
        0, 1 -> compared(scope, depth, choices.pick(ORDER))
        2 -> compared(scope, depth, choices.pick(EQUALITY))
        3 -> "(${of(Type.BOOLEAN, scope, depth)} ${choices.pick(LOGIC)} ${of(Type.BOOLEAN, scope, depth)})"
        4 -> "!(${of(Type.BOOLEAN, scope, depth)})"
        5 -> range(scope, depth)
        6 -> equal(program.type(1).let { if (it.kind == Kind.FUNCTION || it.kind == Kind.ARRAY || it.kind == Kind.BOX) Type.STRING else it }.copy(isNullable = true), scope, depth)
        7 -> "(same<Any?>(${of(Type(Kind.ANY, isNullable = choices.chance(30)), scope, depth)}) is ${choices.pick(CHECKED)})"
        else -> equal(Type(Kind.ANY), scope, depth)
    }

    private fun of(type: Type, scope: Scope, depth: Int): String = expressions.of(type, scope, depth - 1)

    private fun compared(scope: Scope, depth: Int, operator: String): String {
        val type = Type(choices.pick(COMPARED))
        return "(${of(type, scope, depth)} $operator ${of(type, scope, depth)})"
    }

    private fun equal(type: Type, scope: Scope, depth: Int): String = "equal<${type.name}>(${of(type, scope, depth)}, ${of(type, scope, depth)})"

    private fun range(scope: Scope, depth: Int): String {
        val type = Type(choices.pick(RANGED))
        val operator = choices.pick(listOf("..", "..<"))
        return "(${of(type, scope, depth)} in (${of(type, scope, depth)})$operator(${of(type, scope, depth)}))"
    }

    private fun narrowed(kind: Kind, text: String): String = if (kind.isNarrow) "$text.to${kind.typeName}()" else text

    private fun bits(kind: Kind, scope: Scope, depth: Int): String {
        val first = of(Type(kind), scope, depth)
        if (choices.chance(50)) return "($first ${choices.pick(LOGIC_BITS)} ${of(Type(kind), scope, depth)})"
        if (choices.chance(15)) return "($first).inv()"
        val shift = choices.pick(if (kind.isUnsigned) SHIFTS.take(2) else SHIFTS)
        return "($first $shift ${of(Type.INT, scope, depth)})"
    }

    private fun converted(kind: Kind, scope: Scope, depth: Int): String {
        val from = choices.pick(Kind.entries.filter { it.isNumeric && it != kind })
        val value = "(${of(Type(from), scope, depth)})"
        val direct = if (from.isFloating && kind.isNarrow) "$value.toInt()" else value
        return "$direct.to${kind.typeName}()"
    }

    private fun step(kind: Kind, scope: Scope): String? {
        val variables = scope.variables.filter { it.isMutable && it.type == Type(kind) }
        if (variables.isEmpty()) return null
        val name = choices.pick(variables).name
        return choices.pick(listOf("$name++", "$name--", "++$name", "--$name")).let { "($it)" }
    }

    private fun function(kind: Kind, scope: Scope, depth: Int): String {
        val value = "(${of(Type(kind), scope, depth)})"
        return when {
            kind.isFloating -> "kotlin.math.${choices.pick(ROUNDING)}$value"
            kind == Kind.INT || kind == Kind.LONG -> when (choices.next(4)) {
                0 -> "$value.${choices.pick(listOf("floorDiv", "mod"))}(${of(Type(kind), scope, depth)})"
                1 -> "$value.${choices.pick(listOf("rotateLeft", "rotateRight"))}(${of(Type.INT, scope, depth)})"
                2 -> "$value.${choices.pick(listOf("takeHighestOneBit", "takeLowestOneBit"))}()"
                else -> "kotlin.math.abs$value"
            }
            else -> "$value.coerceAtLeast(${of(Type(kind), scope, depth)})"
        }
    }

    private fun measured(scope: Scope, depth: Int): String = when (choices.next(9)) {
        0 -> "(${of(Type.STRING, scope, depth)}).length"
        1 -> "(${of(Type.STRING, scope, depth)}).hashCode()"
        2 -> "(${of(Type(Kind.LIST, program.scalar()), scope, depth)}).size"
        3 -> "(${of(Type(Kind.ARRAY, Type.INT), scope, depth)}).${choices.pick(listOf("sum()", "size", "contentHashCode()", "count { it > 2 }"))}"
        4 -> "(${of(Type(Kind.LIST, Type.INT), scope, depth)}).${choices.pick(listOf("sum()", "sumOf { it * 3 }", "fold(7) { a, b -> a * 31 + b }", "indexOf(1)", "maxOrNull() ?: 5"))}".let { "($it)" }
        5 -> "((${of(Type.STRING, scope, depth)}).toIntOrNull() ?: ${of(Type.INT, scope, depth)})"
        6 -> "(${of(Type(Kind.CHAR), scope, depth)}).code"
        7 -> "(${of(Type(choices.pick(listOf(Kind.LONG, Kind.DOUBLE, Kind.ULONG, Kind.BOOLEAN, Kind.FLOAT))), scope, depth)}).hashCode()"
        else -> "(${of(Type(Kind.INT), scope, depth)}).${choices.pick(listOf("countOneBits()", "countLeadingZeroBits()", "countTrailingZeroBits()"))}"
    }

    private companion object {
        val ARITHMETIC = listOf("+", "-", "*")
        val DIVISION = listOf("/", "%")
        val BITS = setOf(Kind.INT, Kind.LONG, Kind.UINT, Kind.ULONG)
        val LOGIC_BITS = listOf("and", "or", "xor")
        val SHIFTS = listOf("shl", "shr", "ushr")
        val EXTREMES = listOf("maxOf", "minOf")
        val ORDER = listOf("<", "<=", ">", ">=")
        val EQUALITY = listOf("==", "!=")
        val LOGIC = listOf("&&", "||", "xor")
        val COMPARED = Kind.entries.filter { it.isScalar && it != Kind.BOOLEAN }
        val RANGED = listOf(Kind.INT, Kind.LONG, Kind.CHAR, Kind.UINT, Kind.ULONG)
        val CHECKED = listOf("Int", "String", "Double", "UInt", "Long", "Number", "Comparable<*>", "CharSequence")
        val ROUNDING = listOf("abs", "floor", "ceil", "truncate", "round", "sqrt", "sign")
    }
}
