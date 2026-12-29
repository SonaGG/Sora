package gg.sona.sora.fuzz.generate

class Program(val choices: Choices) {
    private val names = HashMap<String, Int>()
    private var cost = 0
    private var budget = 0
    private var functionCount = 0

    var allowsFunctions = true

    val classes = ArrayList<ClassModel>()
    val functions = ArrayList<FunctionModel>()
    val globals = ArrayList<Variable>()

    fun name(prefix: String): String = "$prefix${names.merge(prefix, 1, Int::plus)}"

    fun order(): Int = functionCount++

    fun spend(amount: Int): Boolean {
        if (cost + amount.toLong() > budget) return false
        cost += amount
        return true
    }

    fun <T> measured(limit: Int, action: () -> T): Pair<T, Int> {
        val before = cost
        val outer = budget
        cost = 0
        budget = limit
        val result = action()
        val spent = cost
        cost = before
        budget = outer
        return result to maxOf(1, spent)
    }

    fun type(depth: Int = 2): Type {
        val type = when (choices.next(12)) {
            0, 1, 2 -> Type(choices.pick(Kind.entries.filter(Kind::isScalar)))
            3 -> Type.INT
            4 -> Type.STRING
            5 -> if (depth > 0) Type(Kind.LIST, type(depth - 1)) else Type.INT
            6 -> if (depth > 0) Type(Kind.MUTABLE_LIST, type(depth - 1)) else Type.INT
            7 -> Type(Kind.ARRAY, Type(choices.pick(ELEMENTS)))
            8 -> if (depth > 0) Type(Kind.BOX, type(depth - 1)) else Type.INT
            9 -> if (depth > 0) Type(Kind.FUNCTION, Type(choices.pick(Kind.entries.filter(Kind::isScalar)))) else Type.INT
            10 -> when (choices.next(3)) {
                0 -> Type(Kind.ANY)
                1 -> if (depth > 0) Type(Kind.MAP, type(depth - 1)) else Type.STRING
                else -> Type(choices.pick(Kind.entries.filter(Kind::isScalar)))
            }
            else -> if (classes.isEmpty()) Type.INT else Type(Kind.CLASS, declared = choices.pick(classes))
        }
        return if (type.kind != Kind.FUNCTION && choices.chance(NULLABLE)) type.copy(isNullable = true) else type
    }

    fun field(isMutable: Boolean): Type = when (choices.next(8)) {
        0 -> Type(choices.pick(listOf(Kind.LIST, Kind.MUTABLE_LIST, Kind.BOX)), scalar())
        1 -> Type(Kind.ARRAY, Type(choices.pick(ELEMENTS)))
        2 -> if (isMutable) scalar() else Type(Kind.ANY)
        3 -> if (isMutable || classes.isEmpty()) scalar() else Type(Kind.CLASS, declared = choices.pick(classes))
        4 -> scalar().copy(isNullable = true)
        else -> scalar()
    }

    fun scalar(): Type = Type(choices.pick(Kind.entries.filter(Kind::isScalar)))

    companion object {
        private const val NULLABLE = 15
        val ELEMENTS = listOf(Kind.INT, Kind.LONG, Kind.DOUBLE, Kind.BYTE, Kind.FLOAT, Kind.SHORT, Kind.CHAR, Kind.BOOLEAN)
    }
}
