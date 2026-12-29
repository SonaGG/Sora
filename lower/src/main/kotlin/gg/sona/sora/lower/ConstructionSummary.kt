package gg.sona.sora.lower

internal class ConstructionSummary(
    val own: FieldSet,
    val nested: FieldSet,
    val early: FieldSet,
    val repeated: FieldSet,
    val storedOnReturn: FieldSet?,
    val storedOnEscape: FieldSet?,
) {
    val written: FieldSet = own + nested
}
