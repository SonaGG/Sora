package gg.sona.sora.lower

internal class FieldSlot(
    val key: Any,
    val representation: Representation,
    val offset: Int,
    val aliasGroup: Int,
    val number: Int,
    parts: List<FieldSlot> = emptyList(),
) {
    val declaration: Declaration? get() = key as? Declaration

    val parts: List<FieldSlot> = parts.ifEmpty { listOf(this) }

    val untracked: FieldSlot get() = FieldSlot(key, representation, offset, 0, 0, if (representation.isTuple) parts.map(FieldSlot::untracked) else emptyList())
}
