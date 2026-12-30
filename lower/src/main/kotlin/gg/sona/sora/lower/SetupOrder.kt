package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class SetupOrder(private val program: ProgramLowering) {
    private val quiet = HashMap<Declaration, Boolean>()

    fun isUnited(type: Declaration): Boolean = type.source.library.unitesSetup

    fun supertypes(type: Declaration): List<Declaration> {
        if (!isUnited(type) || type.classFlags.kind == ClassKind.INTERFACE || type.classFlags.kind == ClassKind.ENUM_ENTRY) return emptyList()
        val interfaces = LinkedHashSet<Declaration>()
        collect(type, interfaces, HashSet())
        return listOfNotNull(program.resolver.superclass(type)) + interfaces
    }

    fun isQuiet(type: Declaration): Boolean = quiet.getOrPut(type) {
        !isUnited(type) || type.classFlags.kind != ClassKind.ENUM_CLASS && !hasStatics(type) && supertypes(type).all(::isSilent)
    }

    private fun isSilent(type: Declaration): Boolean {
        val companion = type.companion ?: return !hasStatics(type) && isQuiet(type)
        val isPlain = program.resolver.superclass(companion) == null && companion.members.none { it.kind == NodeKind.ANONYMOUS_INITIALIZER }
        return isPlain && companion.fields.none(::runs) && !hasStatics(type) && isQuiet(type) && isQuiet(companion)
    }

    private fun hasStatics(type: Declaration): Boolean =
        type.members.any { member -> member.kind == NodeKind.PROPERTY && member.members.any { it.kind == NodeKind.FIELD && it.field.isStatic && runs(it) } }

    private fun runs(field: Declaration): Boolean = field[Slot.INITIALIZER] != IrTree.NONE && field.constant == null

    private fun collect(type: Declaration, found: MutableSet<Declaration>, seen: MutableSet<Declaration>) {
        for (supertype in program.resolver.supertypes(type)) {
            if (supertype.classFlags.kind != ClassKind.INTERFACE || !seen.add(supertype)) continue
            collect(supertype, found, seen)
            if (supertype.functions.any(::isDefault)) found += supertype
        }
    }

    private fun isDefault(function: Declaration): Boolean =
        !function.isAbstract && function[Slot.BODY] != IrTree.NONE && function[Slot.DISPATCH_RECEIVER] != IrTree.NONE
}
