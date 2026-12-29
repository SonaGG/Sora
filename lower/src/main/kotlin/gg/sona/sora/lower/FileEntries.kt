package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal class FileEntries(file: IrFile) {
    private val tree = IrTree()
    private val names = SignatureName(file)
    val functions = ArrayList<Pair<String, Int>>()
    val testInitializers = ArrayList<Int>()
    val exports = ArrayList<Int>()
    var isEager = false
        private set

    init {
        val decoder = IrDecoder(tree)
        for (position in 0..<file.declarationCount) {
            tree.clear()
            val node = file.declaration(position, decoder)
            when (tree.kind(node)) {
                NodeKind.FUNCTION -> {
                    functions.add(nameOf(node) to position)
                    if (hasAnnotation(node, EntryPoint.TEST_INITIALIZER)) testInitializers.add(position)
                    if (hasAnnotation(node, LibraryExports.ANNOTATION)) exports.add(position)
                }
                NodeKind.PROPERTY -> if (hasAnnotation(node, EntryPoint.EAGER)) isEager = true
                else -> Unit
            }
        }
    }

    private fun nameOf(node: Int): String = names.of(SymbolReference(tree[node, Slot.SYMBOL]).signature)

    private fun hasAnnotation(node: Int, annotation: String): Boolean {
        tree.forEachChild(node, Slot.ANNOTATIONS) { if (Annotations.isConstructor(nameOf(it), annotation)) return true }
        return false
    }
}
