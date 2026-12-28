package gg.sona.sora.lower

internal class Closure(
    val methods: List<Declaration>,
    val function: Int,
    val signature: Signature,
    val shape: ClassShape,
    val boundCount: Int,
    val captures: List<Capture>,
    val keys: List<Any>,
) {
    val isEmpty: Boolean get() = shape.own.isEmpty()
}
