package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class ConstantValue(val kind: ConstKind, val bits: Long) {
    fun isImmediate(representation: Representation): Boolean =
        representation.isPrimitive || kind == ConstKind.NULL || kind == ConstKind.STRING

    fun isStorable(representation: Representation): Boolean = representation.isPrimitive || kind == ConstKind.NULL

    fun isZero(representation: Representation): Boolean = isStorable(representation) && bits == 0L

    fun text(source: SourceFile): String? = when (kind) {
        ConstKind.NULL -> "null"
        ConstKind.BOOLEAN -> (bits != 0L).toString()
        ConstKind.CHAR -> bits.toInt().toChar().toString()
        ConstKind.STRING -> source.string(bits.toInt())
        ConstKind.FLOAT, ConstKind.DOUBLE -> null
        else -> bits.toString()
    }

    companion object {
        private val TARGETS = mapOf(
            "Byte" to ConstKind.BYTE, "Short" to ConstKind.SHORT, "Char" to ConstKind.CHAR, "Int" to ConstKind.INT, "Long" to ConstKind.LONG,
        )
        private val CONVERSIONS = listOf("Byte", "Short", "Int", "Long")
            .flatMap { owner -> TARGETS.map { (target, kind) -> "kotlin/$owner.to$target" to kind } }.toMap()

        fun of(source: SourceFile, tree: IrTree, node: Int): ConstantValue? = when (tree.kind(node)) {
            NodeKind.CONST -> literal(tree, node)
            NodeKind.CALL -> CONVERSIONS[source.name(SymbolReference(tree[node, Slot.SYMBOL]))]?.let { target ->
                of(source, tree, tree[node, Slot.ARGUMENTS])?.let { ConstantValue(target, convert(it.bits, target)) }
            }
            else -> null
        }

        private fun literal(tree: IrTree, node: Int): ConstantValue {
            val kind = ConstKind.entries[tree[node, Slot.CONST_KIND]]
            val bits = if (kind == ConstKind.STRING) tree[node, Slot.CONST_LOW].toLong() else tree.long(node, Slot.CONST_LOW)
            return ConstantValue(kind, if (kind == ConstKind.NULL) 0 else bits)
        }

        private fun convert(bits: Long, target: ConstKind): Long = when (target) {
            ConstKind.BYTE -> bits.toByte().toLong()
            ConstKind.SHORT -> bits.toShort().toLong()
            ConstKind.CHAR -> bits.toInt().toChar().code.toLong()
            ConstKind.INT -> bits.toInt().toLong()
            else -> bits
        }
    }
}
