package gg.sona.sora.lower.ownership

internal class SelfFacts(
    val variables: List<Variable>,
    val type: ValueType,
    val role: SelfRole,
    val fields: List<SelfField>,
    val hasOwnedBase: Boolean,
    val constructed: Spot? = null,
)
