package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class ObjectiveMangler(private val resolver: Resolver) {
    fun signature(function: Declaration): String? {
        val owner = function.owner ?: return null
        if (function.isSynthetic || function[Slot.EXTENSION_RECEIVER] != IrTree.NONE) return null
        if (resolver.ancestors(owner).none { it.name == ObjectiveNames.OBJECT }) return null
        if (function.kind == NodeKind.CONSTRUCTOR) {
            return Annotations.texts(function, ObjectiveNames.CONSTRUCTOR)?.firstOrNull()?.let { "$PREFIX$it#Constructor" }
        }
        val selector = selector(function) ?: return null
        return if (function.parent?.kind == NodeKind.PROPERTY) "$PREFIX$selector#Accessor" else "$PREFIX$selector"
    }

    private fun selector(function: Declaration): String? =
        Annotations.texts(function, ObjectiveNames.METHOD)?.firstOrNull() ?: resolver.overridden(function).firstNotNullOfOrNull(::selector)

    private companion object {
        const val PREFIX = "objc:"
    }
}
