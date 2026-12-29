package gg.sona.sora.fuzz.generate

class Expressions(private val program: Program) {
    private val choices = program.choices
    val literals = Literals(program)
    private val numbers = NumberExpressions(program, this)
    private val texts = TextExpressions(program, this)
    private val collections = CollectionExpressions(program, this)

    fun of(type: Type, scope: Scope, depth: Int): String {
        if (depth <= 0 || !program.spend(scope.weight)) return leaf(type, scope)
        return when (choices.next(10)) {
            0, 1 -> leaf(type, scope)
            2 -> conditional(type, scope, depth)
            3 -> called(type, scope, depth) ?: leaf(type, scope)
            4 -> member(type, scope, depth) ?: leaf(type, scope)
            5 -> wrapped(type, scope, depth)
            else -> specific(type, scope, depth)
        }
    }

    fun leaf(type: Type, scope: Scope): String {
        val fitting = scope.variables.filter { fits(it.type, type) }
        if (fitting.isEmpty() || choices.chance(25)) return literals.hidden(type)
        return fitting[fitting.size - 1 - choices.next(fitting.size)].name
    }

    fun fits(from: Type, to: Type): Boolean {
        if (from.isNullable && !to.isNullable) return false
        val source = from.required
        val target = to.required
        if (source == target) return true
        return when (target.kind) {
            Kind.ANY -> source.kind.isScalar || source.kind == Kind.CLASS
            Kind.LIST -> source.kind == Kind.MUTABLE_LIST && source.argument == target.argument
            Kind.CLASS -> source.kind == Kind.CLASS && generateSequence(source.declared) { it.parent }.any { it == target.declared }
            else -> false
        }
    }

    fun arguments(types: List<Type>, scope: Scope, depth: Int): String = types.joinToString { of(it, scope, depth - 1) }

    private fun specific(type: Type, scope: Scope, depth: Int): String {
        if (type.isNullable) return of(if (choices.chance(30)) type else type.required, scope, depth - 1)
        return when {
            type.kind.isNumeric -> numbers.of(type.kind, scope, depth)
            type.kind == Kind.CHAR -> numbers.character(scope, depth)
            type.kind == Kind.BOOLEAN -> numbers.condition(scope, depth)
            type.kind == Kind.STRING -> texts.of(scope, depth)
            type.kind == Kind.ANY -> "any(${of(choices.pick(listOf(Type.INT, Type.STRING, program.scalar())), scope, depth - 1)})"
            type.kind == Kind.CLASS -> instance(checkNotNull(type.declared), scope, depth)
            type.kind == Kind.FUNCTION -> lambda(checkNotNull(type.argument), scope, depth)
            else -> collections.of(type, scope, depth)
        }
    }

    private fun lambda(result: Type, scope: Scope, depth: Int): String {
        val inner = scope.lambda(LAMBDA_CALLS)
        val parameter = Variable(program.name("p"), Type.INT)
        inner.add(parameter)
        return "({ ${parameter.name}: Int -> ${of(result, inner, depth - 1)} })"
    }

    private fun instance(model: ClassModel, scope: Scope, depth: Int): String {
        val concrete = literals.concrete(model)
        if (concrete.form == ClassForm.ENUM || concrete.form == ClassForm.OBJECT) return literals.of(Type(Kind.CLASS, declared = concrete))
        return "${concrete.name}(${arguments(concrete.fields.map(Variable::type), scope, depth)})"
    }

    private fun conditional(type: Type, scope: Scope, depth: Int): String {
        val condition = of(Type.BOOLEAN, scope, depth - 1)
        val first = of(type, scope, depth - 1)
        if (choices.chance(70)) return "(if ($condition) $first else ${of(type, scope, depth - 1)})"
        val second = of(Type.BOOLEAN, scope, depth - 2)
        return "(when { $condition -> $first; $second -> ${of(type, scope, depth - 2)}; else -> ${of(type, scope, depth - 1)} })"
    }

    private fun called(type: Type, scope: Scope, depth: Int): String? {
        val functions = program.functions.filter { it.result == type && it.order < scope.order && (scope.isSuspending || !it.isSuspending) && it.cost * scope.weight < CALL_LIMIT }
        if (functions.isEmpty()) return null
        val function = choices.pick(functions)
        if (!program.spend(function.cost * scope.weight)) return null
        return "${function.name}(${arguments(function.parameters, scope, depth)})"
    }

    private fun member(type: Type, scope: Scope, depth: Int): String? {
        val members = scope.variables.flatMap { variable -> members(variable, type, scope, depth) }
        if (members.isEmpty()) return null
        return choices.pick(members)()
    }

    private fun members(variable: Variable, type: Type, scope: Scope, depth: Int): List<() -> String> {
        val owner = variable.type
        val access = if (owner.isNullable) "?." else "."
        if (owner.isNullable && !type.isNullable) return emptyList()
        val wanted = type.required
        return when (owner.kind) {
            Kind.BOX -> if (fits(checkNotNull(owner.argument), type)) listOf { "${variable.name}${access}value" } else emptyList()
            Kind.LIST, Kind.MUTABLE_LIST, Kind.ARRAY -> when {
                owner.isNullable || owner.argument != type -> emptyList()
                else -> listOf { "${variable.name}[${index(variable.name, scope, depth)}]" }
            }
            Kind.FUNCTION -> if (owner.isNullable || owner.argument != type) emptyList() else listOf { "${variable.name}(${of(Type.INT, scope, depth - 1)})" }
            Kind.CLASS -> {
                val model = checkNotNull(owner.declared)
                val fields = model.allFields.filter { fits(it.type, type) }.map { { "${variable.name}$access${it.name}" } }
                val methods = model.allMethods.filter { it.result.required == wanted && fits(it.result, type) && it.order < scope.order && it.cost * scope.weight < CALL_LIMIT }
                fields + methods.map { method -> { program.spend(method.cost * scope.weight); "${variable.name}$access${method.name}(${arguments(method.parameters, scope, depth)})" } }
            }
            else -> emptyList()
        }
    }

    fun index(collection: String, scope: Scope, depth: Int): String = when (choices.next(24)) {
        0, 1 -> "${choices.next(4)}"
        2 -> of(Type.INT, scope, depth - 1)
        3 -> "$collection.size"
        4, 5, 6 -> "$collection.size - 1"
        else -> "wrap(${of(Type.INT, scope, depth - 1)}, $collection.size)"
    }

    private fun wrapped(type: Type, scope: Scope, depth: Int): String = when (choices.next(7)) {
        0 -> "(try { ${of(type, scope, depth - 1)} } catch (e: Exception) { ${of(type, scope, depth - 1)} })"
        1 -> "run { ${of(type, scope.inlined(1), depth - 1)} }"
        2 -> if (type.isNullable) leaf(type, scope) else "(same<${type.copy(isNullable = true).name}>(${of(type.copy(isNullable = true), scope, depth - 1)}) ?: ${of(type, scope, depth - 1)})"
        3 -> "same(${of(type, scope, depth - 1)})"
        4 -> if (scope.isSuspending) "pause(${of(type, scope, depth - 1)})" else "Box<${type.name}>(${of(type, scope, depth - 1)}).value"
        5 -> if (scope.isSuspending) "quick(${of(type, scope, depth - 1)})" else "pick(${of(Type.BOOLEAN, scope, depth - 1)}, ${of(type, scope, depth - 1)}, ${of(type, scope, depth - 1)})"
        else -> shared(type, scope, depth)
    }

    private fun shared(type: Type, scope: Scope, depth: Int): String {
        val bound = program.scalar()
        val inner = scope.inlined(1).nested()
        val value = of(bound, scope, depth - 1)
        val variable = Variable(program.name("q"), bound)
        inner.add(variable)
        return "($value).let { ${variable.name} -> ${of(type, inner, depth - 1)} }"
    }

    companion object {
        const val LAMBDA_CALLS = 8
        const val CALL_LIMIT = 3000
    }
}
