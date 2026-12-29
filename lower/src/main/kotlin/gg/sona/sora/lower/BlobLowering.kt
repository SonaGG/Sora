package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class BlobLowering(private val context: LoweringContext) {
    private val tree = context.tree

    fun lower(node: Int, callee: Declaration): Int {
        val elements = tree[node, Slot.ARGUMENTS].takeIf { it != Flow.NONE && tree.kind(it) == NodeKind.VARARG }
        val nodes = elements?.let { context.children(it, Slot.ELEMENTS) }.orEmpty()
        val bytes = ByteArray(nodes.size) { index ->
            val value = ConstantValue.of(context.source, tree, nodes[index]) ?: throw UnsupportedFeatureException("Blob that is not constant")
            value.bits.toByte()
        }
        val type = checkNotNull(context.program.types.declaration(callee.scope, callee[Slot.TYPE]))
        return context.builder.objectAddress(context.program.classes.blob(type, bytes))
    }

    companion object {
        const val INTRINSIC = "IMMUTABLE_BLOB"
        const val CLASS = "kotlin.native/ImmutableBlob"
    }
}
