package gg.sona.sora.lower.ownership

internal class CheckedFunction(
    val name: String,
    val site: Site,
    val self: SelfFacts?,
    val parameters: List<Pair<Variable, Mode>>,
    val result: Mode,
    val resultType: ValueType,
    val label: Label,
    val body: Step,
    val end: Site = site,
)
