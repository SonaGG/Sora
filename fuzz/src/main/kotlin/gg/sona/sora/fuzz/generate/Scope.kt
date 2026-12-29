package gg.sona.sora.fuzz.generate

class Scope(
    val returned: Type?,
    val isSuspending: Boolean,
    val weight: Int,
    val order: Int,
    val labels: List<String> = emptyList(),
    val yields: Type? = null,
    variables: List<Variable> = emptyList(),
) {
    private val own = ArrayList(variables)

    val variables: List<Variable> get() = own

    fun add(variable: Variable) {
        own.add(variable)
    }

    fun nested(): Scope = Scope(returned, isSuspending, weight, order, labels, yields, own)

    fun loop(iterations: Int, label: String): Scope =
        Scope(returned, isSuspending, weight * maxOf(1, iterations), order, labels + label, yields, own)

    fun lambda(calls: Int): Scope = Scope(null, isSuspending = false, weight * calls, order, variables = own.toList())

    fun inlined(calls: Int): Scope = Scope(null, isSuspending, weight * calls, order, variables = own)

    fun yielding(type: Type): Scope = Scope(null, isSuspending = false, weight, order, yields = type, variables = own)

    fun repeated(iterations: Int): Scope = Scope(returned, isSuspending, weight * iterations, order, yields = yields, variables = own)

    fun suspending(): Scope = Scope(null, isSuspending = true, weight, order, variables = own)

    fun withoutReceiver(): Scope = Scope(returned, isSuspending, weight, order, variables = own.filter { it.name != "self" })
}
