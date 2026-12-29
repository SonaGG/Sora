package gg.sona.sora.fuzz.generate

class UpdateStatements(private val program: Program, private val expressions: Expressions, private val lines: Lines) {
    private val choices = program.choices

    fun add(scope: Scope) {
        val yields = scope.yields
        if (yields != null && choices.chance(50)) {
            lines.add("yield(${expressions.of(yields, scope, 2)})")
            return
        }
        val actions = scope.variables.flatMap { actions(it, scope) }
        if (actions.isEmpty()) lines.add("trace(text(${expressions.of(program.scalar(), scope, 2)}))") else lines.add(choices.pick(actions)())
    }

    private fun actions(variable: Variable, scope: Scope): List<() -> String> = buildList {
        val type = variable.type
        val name = variable.name
        if (variable.isMutable) add { assign(name, type, scope) }
        if (type.isNullable) return@buildList
        when (type.kind) {
            Kind.MUTABLE_LIST -> {
                val element = checkNotNull(type.argument)
                add { "if ($name.size < 40) $name.add(${expressions.of(element, scope, 2)})" }
                add { "$name[${expressions.index(name, scope, 2)}] = ${expressions.of(element, scope, 2)}" }
                add { choices.pick(REMOVALS).replace("$", name) }
            }
            Kind.ARRAY -> {
                val element = checkNotNull(type.argument)
                add { "$name[${expressions.index(name, scope, 2)}] = ${expressions.of(element, scope, 2)}" }
                if (element.kind == Kind.INT || element.kind == Kind.LONG || element.kind == Kind.DOUBLE) {
                    add { "$name[${expressions.index(name, scope, 1)}] ${choices.pick(COMPOUND)} ${expressions.of(element, scope, 2)}" }
                }
            }
            Kind.MAP -> {
                add { "$name[small(${expressions.of(Type.INT, scope, 2)})] = ${expressions.of(checkNotNull(type.argument), scope, 2)}" }
                add { "$name.remove(small(${expressions.of(Type.INT, scope, 1)}))" }
            }
            Kind.BOX -> add { assign("$name.value", checkNotNull(type.argument), scope) }
            Kind.CLASS -> checkNotNull(type.declared).allFields.filter { it.isMutable }.forEach { field -> add { assign("$name.${field.name}", field.type, scope) } }
            else -> {}
        }
    }

    private fun assign(target: String, type: Type, scope: Scope): String {
        val value = expressions.of(type, scope, 3)
        val isPlain = type.isNullable || type.kind.isNarrow || !type.kind.isNumeric
        return when {
            type.kind == Kind.STRING && !type.isNullable -> "$target = clip($value)"
            type.kind == Kind.LIST && !type.isNullable -> "$target = ($value).take(20)"
            isPlain || choices.chance(50) -> "$target = $value"
            else -> "$target ${choices.pick(COMPOUND)} $value"
        }
    }

    private companion object {
        val COMPOUND = listOf("+=", "-=", "*=")
        val REMOVALS = listOf("$.removeLastOrNull()", "$.clear()", "$.reverse()", "if ($.isNotEmpty()) $.removeAt(0)", "if ($.isNotEmpty()) $.removeAt($.size / 2)")
    }
}
