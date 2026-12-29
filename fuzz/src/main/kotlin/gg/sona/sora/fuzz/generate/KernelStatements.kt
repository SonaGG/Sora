package gg.sona.sora.fuzz.generate

class KernelStatements(private val program: Program, private val expressions: Expressions, private val lines: Lines) {
    private val choices = program.choices

    fun add(scope: Scope) {
        val length = choices.pick(LENGTHS)
        if (!program.spend(scope.weight * maxOf(1, length / 8))) return
        val kind = choices.pick(KINDS)
        val names = List(choices.count(1..3)) { program.name("k") }
        for (name in names) {
            val size = if (choices.chance(80)) length else choices.pick(LENGTHS)
            lines.add("val $name = ${kind.typeName}Array($size) { (it * ${choices.count(1..9)} - ${choices.next(40)}).to${kind.typeName}() }")
        }
        val total = program.name("t")
        lines.add("var $total: ${kind.typeName} = ${expressions.of(Type(kind), scope, 1)}")
        lines.block("try {") {
            val index = program.name("j")
            lines.block("for ($index in ${range(names.first(), length, scope)}) {") {
                repeat(choices.count(1..4)) { statement(kind, names, total, index) }
            }
        }
        lines.block("catch (e: IndexOutOfBoundsException) {") { lines.add("trace(\"outside\")") }
        lines.add("trace(text($total) + ${names.joinToString(" + ") { "text($it)" }})")
    }

    private fun range(array: String, length: Int, scope: Scope): String {
        val start = choices.pick(listOf("0", "1", "2", "small(${expressions.of(Type.INT, scope, 1)})"))
        return when (choices.next(6)) {
            0 -> "$array.indices"
            1 -> "$start until $array.size"
            2 -> "$start until $length"
            3 -> "$start until $array.size step ${choices.count(1..4)}"
            4 -> "$array.size - 1 downTo $start"
            else -> "$start..$array.size - ${choices.next(4)}"
        }
    }

    private fun statement(kind: Kind, arrays: List<String>, total: String, index: String) {
        val value = value(kind, arrays, total, index, 2)
        when (choices.next(6)) {
            0, 1, 2 -> lines.add("${element(arrays, index)} = $value")
            3 -> lines.add("$total = $value")
            4 -> lines.add("if (${element(arrays, index)} ${choices.pick(listOf("<", ">", "==", "!="))} ${value(kind, arrays, total, index, 1)}) ${element(arrays, index)} = $value")
            else -> lines.add("if (${element(arrays, index)} > ${value(kind, arrays, total, index, 1)}) $total = $value")
        }
    }

    private fun element(arrays: List<String>, index: String): String = "${choices.pick(arrays)}[$index${choices.pick(OFFSETS)}]"

    private fun value(kind: Kind, arrays: List<String>, total: String, index: String, depth: Int): String {
        if (depth == 0) {
            return when (choices.next(5)) {
                0, 1, 2 -> element(arrays, index)
                3 -> total
                else -> "$index.to${kind.typeName}()"
            }
        }
        val first = value(kind, arrays, total, index, depth - 1)
        val second = value(kind, arrays, total, index, depth - 1)
        val text = when (choices.next(7)) {
            0, 1 -> "($first + $second)"
            2 -> "($first - $second)"
            3 -> "($first * $second)"
            4 -> "minOf($first, $second)"
            5 -> "(if ($first < $second) $second else $first)"
            else -> if (kind == Kind.INT || kind == Kind.LONG) "($first ${choices.pick(listOf("and", "or", "xor"))} $second)" else "($first + $second)"
        }
        return if (kind.isNarrow) "$text.to${kind.typeName}()" else text
    }

    private companion object {
        val LENGTHS = listOf(3, 1, 8, 17, 33, 64, 100)
        val KINDS = listOf(Kind.INT, Kind.LONG, Kind.DOUBLE, Kind.FLOAT, Kind.BYTE, Kind.SHORT)
        val OFFSETS = listOf("", "", "", "", " + 1", " - 1", " + 2", " - 3")
    }
}
