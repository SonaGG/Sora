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
    private val forLoopOrigins = HashMap<Int, Boolean>()
    private val lineTables = HashMap<Int, LineTable>()
    private val bounds = HashMap<Int, Int>()
    private val types = arrayOfNulls<DecodedType>(file.typeCount)
    internal val resolved = SymbolCache(file.signatureCount)
    internal val declared = SymbolCache(file.signatureCount)
    internal val representations = arrayOfNulls<Representation>(file.typeCount)
    internal val owners = arrayOfNulls<Boolean>(file.typeCount)

    internal val scope = Scope(this)

    val packageName: String by lazy {
        val tree = IrTree()
        file.qualifiedName(tree, tree[file.header(IrDecoder(tree)), Slot.PACKAGE_NAME])
    }

    internal val unit: String by lazy { "${library.name}/$packageName/${lines.path.substringAfterLast('/').substringAfterLast('\\')}" }

    internal val staticFields: List<Declaration> by lazy {
        topLevel.indices.map(::declaration).filter { it.kind == NodeKind.PROPERTY }.flatMap { it.members }.filter { it.kind == NodeKind.FIELD }
    }

    internal fun lines(tree: IrTree, owner: Int): LineTable = when {
        tree[owner, Slot.FILE_ENTRY] != IrTree.NONE -> LineTable.of(file, tree, owner)
        else -> lineTables.getOrPut(tree[owner, Slot.FILE_ENTRY_ID]) { LineTable.of(file, tree, owner) }
    }

    internal val lines: LineTable by lazy {
        val tree = IrTree()
        LineTable.of(file, tree, file.header(IrDecoder(tree)))
    }

    fun declaration(position: Int): Declaration = topLevel[position] ?: decode(position)

    fun name(symbol: SymbolReference): String =
        if (symbol.signature >= names.size) file.wrapperName(symbol.signature) else name(symbol.signature)

    internal fun name(signature: Int): String = names[signature] ?: SignatureName(file).of(signature).also { names[signature] = it }

    internal fun identity(symbol: SymbolReference): Long {
        hasher.hash(file, symbol.signature)
        return if (hasher.isPublic) hasher.low xor hasher.high else 0
    }

    internal fun hash(symbol: SymbolReference): Long {
        val tree = IrTree(SMALL_TREE)
        val node = file.signature(symbol.signature, IrDecoder(tree))
        check(tree.kind(node) == NodeKind.COMMON_SIGNATURE && tree[node, Slot.HAS_HASH] != 0) { "${name(symbol)} has no hash" }
        return tree.long(node, Slot.HASH_LOW)
    }

    internal fun isPrivate(symbol: SymbolReference): Boolean = SignatureName.PRIVATE_MARK in name(symbol)

    internal fun type(index: Int): DecodedType = types[index] ?: run {
        val tree = IrTree(SMALL_TREE)
        DecodedType(tree, file.type(index, IrDecoder(tree))).also { types[index] = it }
    }

    fun string(index: Int): String = file.string(index)

    internal fun bound(typeParameter: SymbolReference): Int? = bounds[typeParameter.code]

    internal fun isForLoop(origin: Int): Boolean = origin != IrTree.NONE && forLoopOrigins.getOrPut(origin) { string(origin) == "FOR_LOOP" }

    private fun decode(position: Int): Declaration {
        val tree = IrTree()
        val declaration = Declaration(scope, tree, file.declaration(position, IrDecoder(tree)), null)
        topLevel[position] = declaration
        register(declaration)
        return declaration
    }

    private fun register(declaration: Declaration) {
        hasher.hash(file, declaration.symbol.signature)
        library.declarations.putIfAbsent(hasher.fingerprint(), declaration)
        declaration.typeParameters.forEach { parameter ->
            val supertypes = declaration.tree[parameter, Slot.SUPER_TYPES]
            if (declaration.tree.count(supertypes) > 0) bounds[declaration.tree[parameter, Slot.SYMBOL]] = declaration.tree.element(supertypes, 0)
        }
        declaration.members.forEach(::register)
    }

    private companion object {
        const val SMALL_TREE = 64
    }
}
