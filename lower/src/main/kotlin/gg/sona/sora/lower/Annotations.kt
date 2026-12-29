package gg.sona.sora.lower

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference

internal object Annotations {
    fun has(declaration: Declaration, annotation: String): Boolean = has(declaration, declaration.node, annotation)

    fun has(declaration: Declaration, node: Int, annotation: String): Boolean {
        val tree = declaration.tree
        tree.forEachChild(node, Slot.ANNOTATIONS) {
            if (isConstructor(declaration.source.name(SymbolReference(tree[it, Slot.SYMBOL])), annotation)) return true
        }
        return false
    }

    fun numbers(declaration: Declaration, annotation: String): List<Long>? {
        val tree = declaration.tree
        tree.forEachChild(declaration.node, Slot.ANNOTATIONS) { node ->
            if (!isConstructor(declaration.source.name(SymbolReference(tree[node, Slot.SYMBOL])), annotation)) return@forEachChild
            return buildList { tree.forEachChild(node, Slot.ARGUMENTS) { add(tree.long(it, Slot.CONST_LOW)) } }
        }
        return null
    }

    fun argument(declaration: Declaration, annotation: String): String? {
        val tree = declaration.tree
        tree.forEachChild(declaration.node, Slot.ANNOTATIONS) { node ->
            if (!isConstructor(declaration.source.name(SymbolReference(tree[node, Slot.SYMBOL])), annotation)) return@forEachChild
            val argument = tree[node, Slot.ARGUMENTS]
            val isText = tree.kind(argument) == NodeKind.CONST && tree[argument, Slot.CONST_KIND] == ConstKind.STRING.ordinal
            if (isText) return declaration.source.string(tree[argument, Slot.CONST_LOW])
        }
        return null
    }

    fun texts(declaration: Declaration, annotation: String): List<String>? {
        val tree = declaration.tree
        tree.forEachChild(declaration.node, Slot.ANNOTATIONS) { node ->
            if (!isConstructor(declaration.source.name(SymbolReference(tree[node, Slot.SYMBOL])), annotation)) return@forEachChild
            return buildList {
                tree.forEachChild(node, Slot.ARGUMENTS) { argument ->
                    val isText = tree.kind(argument) == NodeKind.CONST && tree[argument, Slot.CONST_KIND] == ConstKind.STRING.ordinal
                    add(if (isText) declaration.source.string(tree[argument, Slot.CONST_LOW]) else "")
                }
            }
        }
        return null
    }

    fun isConstructor(name: String, annotation: String): Boolean =
        name.length == annotation.length + CONSTRUCTOR.length && name.startsWith(annotation) && name.endsWith(CONSTRUCTOR)

    private const val CONSTRUCTOR = ".<init>"
}
