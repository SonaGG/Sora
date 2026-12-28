package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot

internal class LineTable private constructor(val path: String, private val firstLine: Int, private val starts: IntArray) {
    fun line(offset: Int): Int = index(offset) + firstLine + 1

    fun column(offset: Int): Int = index(offset).let { if (it < 0) 0 else offset - starts[it] + 1 }

    private fun index(offset: Int): Int = starts.binarySearch(offset).let { if (it < 0) -it - 2 else it }

    companion object {
        fun of(file: IrFile, tree: IrTree, owner: Int): LineTable {
            val inline = tree[owner, Slot.FILE_ENTRY]
            return if (inline != IrTree.NONE) read(file, tree, inline) else byId(file, tree[owner, Slot.FILE_ENTRY_ID])
        }

        private fun byId(file: IrFile, id: Int): LineTable {
            val tree = IrTree()
            return read(file, tree, file.fileEntry(id, IrDecoder(tree)))
        }

        private fun read(file: IrFile, tree: IrTree, entry: Int): LineTable {
            val name = tree[entry, Slot.FILE_NAME]
            val text = tree[entry, Slot.FILE_NAME_TEXT]
            val block = tree[entry, Slot.LINE_STARTS]
            return LineTable(
                if (name == IrTree.NONE) tree.text(text) else file.string(name),
                tree[entry, Slot.FIRST_RELEVANT_LINE],
                IntArray(tree.count(block)) { tree.element(block, it) },
            )
        }
    }
}
