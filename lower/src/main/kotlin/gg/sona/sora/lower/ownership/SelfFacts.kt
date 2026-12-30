package gg.sona.sora.lower.ownership

internal class SelfFacts(
    val variables: List<Variable>,
    val type: ValueType,
    val role: SelfRole,
    val fields: List<Pair<Field, ValueType>>,
    val hasOwnedBase: Boolean,
)
