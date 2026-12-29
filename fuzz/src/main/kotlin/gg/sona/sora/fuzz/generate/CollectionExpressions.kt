package gg.sona.sora.fuzz.generate

class CollectionExpressions(private val program: Program, private val expressions: Expressions) {
    private val choices = program.choices

    fun of(type: Type, scope: Scope, depth: Int): String {
        val element = checkNotNull(type.argument)
        return when (type.kind) {
            Kind.LIST -> list(element, scope, depth)
            Kind.MUTABLE_LIST -> when (choices.next(3)) {
                0 -> "(${expressions.of(Type(Kind.LIST, element), scope, depth - 1)}).toMutableList()"
                1 -> "MutableList<${element.name}>(${choices.next(6)})${counted(element, scope, depth)}"
                else -> literal("mutableListOf<${element.name}>", element, scope, depth)
            }
            Kind.ARRAY -> array(type, element, scope, depth)
            Kind.BOX -> "Box<${element.name}>(${expressions.of(element, scope, depth - 1)})"
            else -> List(choices.count(0..3)) { "${choices.next(5)} to ${expressions.of(element, scope, depth - 1)}" }
                .joinToString(prefix = "mutableMapOf<Int, ${element.name}>(", postfix = ")")
        }
    }

    private fun list(element: Type, scope: Scope, depth: Int): String {
        val list = { "(${expressions.of(Type(Kind.LIST, element), scope, depth - 1)})" }
        val limit = "small(${expressions.of(Type.INT, scope, depth - 1)})"
        return when (choices.next(9)) {
            0, 1 -> literal("listOf<${element.name}>", element, scope, depth)
            2 -> "List<${element.name}>(${choices.next(6)})${counted(element, scope, depth)}"
            3 -> mapped(element, scope, depth)
            4 -> "${list()}.${choices.pick(PARTS)}($limit)"
            5 -> "${list()}.reversed()"
            6 -> if (element.kind.isScalar && !element.isNullable) "${list()}.${choices.pick(SORTS)}" else list()
            7 -> "(${list()}.take(20) + ${list()}.take(20))"
            else -> filtered(element, scope, depth)
        }
    }

    private fun mapped(element: Type, scope: Scope, depth: Int): String {
        val from = program.scalar()
        val source = "(${expressions.of(Type(Kind.LIST, from), scope, depth - 1)})"
        val inner = scope.inlined(CALLS).nested()
        val parameter = Variable(program.name("m"), from)
        inner.add(parameter)
        val function = choices.pick(listOf("map", "asSequence().map"))
        val scoped = if (function == "map") inner else scope.lambda(CALLS).also { it.add(parameter) }
        val result = "$source.$function { ${parameter.name} -> ${expressions.of(element, scoped, depth - 1)} }"
        return if (function == "map") result else "$result.toList()"
    }

    private fun filtered(element: Type, scope: Scope, depth: Int): String {
        val source = "(${expressions.of(Type(Kind.LIST, element), scope, depth - 1)})"
        val inner = scope.inlined(CALLS).nested()
        val parameter = Variable(program.name("m"), element)
        inner.add(parameter)
        return "$source.${choices.pick(listOf("filter", "dropWhile", "takeWhile"))} { ${parameter.name} -> ${expressions.of(Type.BOOLEAN, inner, depth - 1)} }"
    }

    private fun array(type: Type, element: Type, scope: Scope, depth: Int): String {
        val source = { "(${expressions.of(type, scope, depth - 1)})" }
        val number = { expressions.of(Type.INT, scope, depth - 1) }
        return when (choices.next(6)) {
            0, 1 -> literal("${element.name.lowercase()}ArrayOf", element, scope, depth)
            2, 3 -> "${element.name}Array(${choices.next(9)})${counted(element, scope, depth)}"
            4 -> "${source()}.copyOf(small(${number()}))"
            else -> "${source()}.copyOfRange(small(${number()}), small(${number()}))"
        }
    }

    private fun counted(element: Type, scope: Scope, depth: Int): String {
        val inner = scope.inlined(CALLS).nested()
        val parameter = Variable(program.name("n"), Type.INT)
        inner.add(parameter)
        return " { ${parameter.name} -> ${expressions.of(element, inner, depth - 1)} }"
    }

    private fun literal(function: String, element: Type, scope: Scope, depth: Int): String =
        List(choices.count(0..4)) { expressions.of(element, scope, depth - 1) }.joinToString(prefix = "$function(", postfix = ")")

    private companion object {
        const val CALLS = 8
        val PARTS = listOf("take", "drop", "takeLast", "dropLast")
        val SORTS = listOf("sorted()", "sortedDescending()", "distinct()", "toSet().toList()")
    }
}
