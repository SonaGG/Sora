package gg.sona.sora.interop

import gg.sona.sora.klib.FunctionFlags
import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.Visibility
import java.security.MessageDigest
import java.util.HexFormat

internal class SignatureList(component: IrComponent) {
    val lines: List<String>

    val digest: String
        get() {
            val digest = MessageDigest.getInstance("SHA-256")
            for (line in lines) digest.update("$line\n".toByteArray())
            return HexFormat.of().formatHex(digest.digest())
        }

    init {
        val lines = ArrayList<String>()
        for (index in 0..<component.fileCount) add(component.file(index), lines)
        this.lines = lines.sorted()
    }

    private fun add(file: IrFile, lines: MutableList<String>) {
        val text = SignatureText(file)
        for (position in 0..<file.declarationCount) {
            val decoder = IrDecoder()
            add(file, decoder.tree, file.declaration(position, decoder), text, lines)
        }
    }

    private fun add(file: IrFile, tree: IrTree, node: Int, text: SignatureText, lines: MutableList<String>) {
        if (tree[node, Slot.ORIGIN] != IrTree.NONE && file.string(tree[node, Slot.ORIGIN]) == Origin.ENUM_MEMBER) return
        if (tree.kind(node) != NodeKind.ENUM_ENTRY && FunctionFlags(tree[node, Slot.FLAGS]).visibility == Visibility.PRIVATE) return
        lines += text.of(SymbolReference(tree[node, Slot.SYMBOL]).signature)
        if (tree.kind(node) == NodeKind.CLASS) tree.forEachChild(node, Slot.DECLARATIONS) { add(file, tree, it, text, lines) }
        if (tree.kind(node) == NodeKind.PROPERTY) {
            for (slot in listOf(Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)) {
                if (tree[node, slot] != IrTree.NONE) add(file, tree, tree[node, slot], text, lines)
            }
        }
    }
}
