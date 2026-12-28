package gg.sona.sora.lower

internal class Closure(
    val methods: List<Declaration>,
    val function: Int,
    val signature: Signature,
    val shape: ClassShape,
    val boundCount: Int,
    val captures: List<Capture>,
    val keys: List<Any>,
    val reflection: Reflection? = null,
) {
    val identity: List<Any>? = reflection?.let { it.identity + shape.own.map(FieldSlot::representation) }

    val isEmpty: Boolean get() = shape.own.isEmpty()
}
