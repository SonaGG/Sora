package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrFile
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.SignatureHasher
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

class SourceFile internal constructor(val library: Library, val file: IrFile) {
    private val hasher = SignatureHasher()
    private val names = arrayOfNulls<String>(file.signatureCount)
    private val topLevel = arrayOfNulls<Declaration>(file.declarationCount)
    internal val representations = arrayOfNulls<Representation>(file.typeCount)

    val packageName: String by lazy {
        val tree = IrTree()
        file.qualifiedName(tree, tree[file.header(IrDecoder(tree)), Slot.PACKAGE_NAME])
    }

    val hasInitializers: Boolean by lazy { topLevel.indices.any { initializes(declaration(it)) } }

    fun declaration(position: Int): Declaration = topLevel[position] ?: decode(position)

    fun name(symbol: SymbolReference): String =
        names[symbol.signature] ?: SignatureName(file).of(symbol.signature).also { names[symbol.signature] = it }

    fun string(index: Int): String = file.string(index)

    private fun decode(position: Int): Declaration {
        val tree = IrTree()
        val declaration = Declaration(this, tree, file.declaration(position, IrDecoder(tree)), null)
        topLevel[position] = declaration
        register(declaration)
        return declaration
    }

    private fun register(declaration: Declaration) {
        hasher.hash(file, declaration.symbol.signature)
        library.declarations.putIfAbsent(hasher.fingerprint(), declaration)
        declaration.members.forEach(::register)
    }

    private fun initializes(declaration: Declaration): Boolean {
        if (declaration.kind != NodeKind.PROPERTY) return false
        val field = declaration[Slot.BACKING_FIELD]
        return field != IrTree.NONE && declaration.tree[field, Slot.INITIALIZER] != IrTree.NONE && !declaration.isConstProperty
    }
}
