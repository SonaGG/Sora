package gg.sona.sora.lower

internal class FieldSlot(val key: Any, val representation: Representation, val offset: Int, val aliasGroup: Int, val number: Int) {
    val declaration: Declaration? get() = key as? Declaration
}
