package gg.sona.sora.klib

import java.util.BitSet

internal class FileVerifier(
    private val file: IrFile,
    private val isInlinable: Boolean,
    private val statistics: KlibStatistics,
) {
    val references = ArrayList<BodyReference>()
    private val bodies = BitSet()
    private val types = BitSet()
    private val signatures = BitSet()
    private val strings = BitSet()
    private val scratch = IrDecoder()

    fun verify() {
        verifyHeader()
        for (position in 0..<file.declarationCount) {
            val decoder = IrDecoder()
            val node = file.declaration(position, decoder)
            verifyNode(decoder.tree, node)
            if (isInlinable) {
                verifyFileEntry(decoder.tree[node, Slot.PREPARED_FILE_ENTRY_ID])
                signature(file.declarationId(position))
            } else {
                check(SymbolReference(decoder.tree[node, Slot.SYMBOL]).signature == file.declarationId(position))
            }
        }
        var next = 0
        while (next < references.size) verifyBody(references[next++])
        for (type in 0..<file.typeCount) type(type)
        for (signature in 0..<file.signatureCount) signature(signature)
        for (string in 0..<file.stringCount) string(string)
        statistics.declarations += file.declarationCount
        statistics.nestedDeclarations -= file.declarationCount
        statistics.bodies += references.size
        statistics.unreferencedBodies += file.bodyCount - references.size
        statistics.types += file.typeCount
        statistics.signatures += file.signatureCount
        statistics.strings += file.stringCount
    }

    private fun verifyHeader() {
        val decoder = IrDecoder()
        val tree = decoder.tree
        val header = file.header(decoder)
        val ids = tree[header, Slot.DECLARATION_IDS]
        check(tree.count(ids) == file.declarationCount)
        tree.forEachElement(ids) { check(file.declarationPosition(it) >= 0) }
        file.qualifiedName(tree, tree[header, Slot.PACKAGE_NAME])
        tree.forEachElement(tree[header, Slot.EXPORTED_SYMBOLS]) { symbol(it) }
        if (!isInlinable) verifyFileEntry(tree, header)
        verifyNode(tree, header)
    }

    private fun verifyBody(reference: BodyReference) {
        val decoder = IrDecoder()
        val node = if (reference.isExpression) {
            file.expressionBody(reference.body, reference.parentStart, decoder)
        } else {
            file.statementBody(reference.body, reference.parentStart, decoder)
        }
        val kind = decoder.tree.kind(node)
        check(reference.isExpression || kind == NodeKind.BLOCK_BODY || kind == NodeKind.SYNTHETIC_BODY) { "Function body is $kind" }
        verifyNode(decoder.tree, node)
    }

    private fun verifyNode(tree: IrTree, node: Int) {
        val kind = tree.kind(node)
        val ordinal = kind.ordinal
        statistics.kinds[ordinal]++
        if (kind == NodeKind.CONST) verifyConst(tree, node)
        if (kind == NodeKind.INLINED_FUNCTION_BLOCK) verifyFileEntry(tree, node)
        if (kind in NodeKind.ANONYMOUS_INITIALIZER..NodeKind.TYPE_ALIAS) statistics.nestedDeclarations++
        if (tree[node, Slot.END_OFFSET] < tree[node, Slot.START_OFFSET]) statistics.misplaced++
        NodeReferences.expectedSymbols[kind]?.let { expected ->
            val symbol = SymbolReference(tree[node, Slot.SYMBOL])
            check(symbol.kind in expected) { "$kind refers to ${symbol.kind}" }
        }
        for (slot in NodeReferences.strings[ordinal]) string(tree[node, slot])
        for (slot in NodeReferences.types[ordinal]) type(tree[node, slot])
        for (slot in NodeReferences.typeLists[ordinal]) tree.forEachElement(tree[node, slot]) { type(it) }
        for (slot in NodeReferences.symbols[ordinal]) if (tree[node, slot] != IrTree.NONE) symbol(tree[node, slot])
        for (slot in NodeReferences.symbolLists[ordinal]) tree.forEachElement(tree[node, slot]) { symbol(it) }
        for (slot in NodeReferences.children[ordinal]) if (tree[node, slot] != IrTree.NONE) verifyNode(tree, tree[node, slot])
        for (slot in NodeReferences.childLists[ordinal]) tree.forEachChild(node, slot) { verifyNode(tree, it) }
        verifyBodies(tree, node, kind)
    }

    private fun verifyBodies(tree: IrTree, node: Int, kind: NodeKind) = when (kind) {
        NodeKind.FUNCTION, NodeKind.CONSTRUCTOR, NodeKind.ANONYMOUS_INITIALIZER -> body(tree, node, Slot.BODY, isExpression = false)
        NodeKind.FIELD, NodeKind.ENUM_ENTRY, NodeKind.VALUE_PARAMETER -> body(tree, node, Slot.INITIALIZER, isExpression = true)
        else -> Unit
    }

    private fun body(tree: IrTree, node: Int, slot: Int, isExpression: Boolean) {
        val body = tree[node, slot]
        if (body == IrTree.NONE) return
        check(!bodies[body]) { "Body $body is referenced twice" }
        bodies.set(body)
        references += BodyReference(file, body, tree[node, Slot.START_OFFSET], isExpression)
    }

    private fun verifyConst(tree: IrTree, node: Int) {
        val kind = tree[node, Slot.CONST_KIND]
        statistics.constants[kind]++
        if (kind == ConstKind.STRING.ordinal) string(tree[node, Slot.CONST_LOW])
    }

    private fun verifyFileEntry(tree: IrTree, node: Int) {
        val entry = tree[node, Slot.FILE_ENTRY_ID]
        if (entry == IrTree.NONE) {
            val embedded = tree[node, Slot.FILE_ENTRY]
            check(embedded != IrTree.NONE)
            check(tree[embedded, Slot.FILE_NAME] != IrTree.NONE || tree.text(tree[embedded, Slot.FILE_NAME_TEXT]).isNotEmpty())
        } else {
            verifyFileEntry(entry)
        }
    }

    private fun verifyFileEntry(entry: Int) {
        scratch.tree.clear()
        val decoded = file.fileEntry(entry, scratch)
        val name = scratch.tree[decoded, Slot.FILE_NAME]
        check(name != IrTree.NONE || scratch.tree[decoded, Slot.FILE_NAME_TEXT] != IrTree.NONE)
        string(name)
    }

    private fun string(string: Int) {
        if (string == IrTree.NONE || strings[string]) return
        strings.set(string)
        file.string(string)
    }

    private fun type(type: Int) {
        if (type <= IrTree.NONE || types[type]) return
        types.set(type)
        val decoder = IrDecoder()
        val tree = decoder.tree
        val node = file.type(type, decoder)
        verifyNode(tree, node)
        if (tree.kind(node) == NodeKind.SIMPLE_TYPE) {
            tree.forEachElement(tree[node, Slot.TYPE_PROJECTIONS]) {
                val projection = TypeProjection(it)
                if (!projection.isStar) type(projection.type)
            }
        }
    }

    private fun symbol(code: Int) {
        val symbol = SymbolReference(code)
        check(symbol.kind in SymbolKind.entries)
        signature(symbol.signature)
    }

    private fun signature(signature: Int) {
        if (signatures[signature]) return
        signatures.set(signature)
        val decoder = IrDecoder()
        val tree = decoder.tree
        val node = file.signature(signature, decoder)
        val kind = tree.kind(node)
        verifyNode(tree, node)
        if (kind == NodeKind.COMMON_SIGNATURE) file.qualifiedName(tree, tree[node, Slot.PACKAGE_NAME])
        if (kind == NodeKind.COMMON_SIGNATURE || kind == NodeKind.LOCAL_SIGNATURE) {
            file.qualifiedName(tree, tree[node, Slot.DECLARATION_NAME])
        }
        if (kind == NodeKind.COMMON_SIGNATURE || kind == NodeKind.ACCESSOR_SIGNATURE) {
            val description = tree[node, Slot.DEBUG_INFO]
            if (description != IrTree.NONE) file.signatureDescription(description)
        }
        val isNested = kind == NodeKind.ACCESSOR_SIGNATURE || kind == NodeKind.FILE_LOCAL_SIGNATURE
        if (isNested || kind == NodeKind.COMPOSITE_SIGNATURE) signature(tree[node, Slot.CONTAINER])
        if (kind == NodeKind.COMPOSITE_SIGNATURE) signature(tree[node, Slot.INNER])
    }
}
