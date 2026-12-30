package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.TraceName
import gg.sona.sora.lower.ownership.Mode
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.Site
import gg.sona.sora.lower.ownership.Violations

internal class ClassRules(private val types: TypeFacts, private val contracts: Contracts, private val violations: Violations) {
    private val checked = HashSet<Declaration>()

    fun check(type: Declaration) {
        if (!checked.add(type) || types.ownership(type) != Ownership.OWNED) return
        val name = type.name.substringAfterLast('/')
        types.resolver.superclass(type)?.let { base ->
            if (types.ownership(base) != Ownership.OWNED) report(type, "extends ${TraceName.of(base)}, which is not @Owned and could keep the object", "Annotate ${base.simpleName} with @Owned, or keep it in a field instead.")
        }
        for (function in inherited(type)) report(type, "inherits ${TraceName.of(function)} from an interface that is not @Owned and could keep the object", "Override it in $name.")
        val closes = type.functions.any(contracts::isClosing) || types.resolver.superclass(type)?.functions?.any(contracts::isClosing) == true
        if (closes && !contracts.isCloseable(type)) report(type, "has a close() but is not AutoCloseable, so an Arc or use { } can not close it", "Implement AutoCloseable.")
        val owned = type.fields.firstOrNull { field -> types.classOf(field.scope, field[Slot.TYPE])?.let(types::ownership) == Ownership.OWNED }
        if (owned != null && type.classFlags.isData) report(type, "is a data class, whose copy() and component functions would give away `${(owned.parent ?: owned).simpleName}`", "Make it a class without data.")
        if (owned != null && !closes) report(type, "owns `${(owned.parent ?: owned).simpleName}` but has no close()", "Implement AutoCloseable and close the field there.")
    }

    private fun inherited(type: Declaration): List<Declaration> {
        val interfaces = types.resolver.ancestors(type).filter { it.classFlags.kind == ClassKind.INTERFACE && types.ownership(it) == Ownership.NONE && it.name != Contracts.CLOSEABLE }
        return interfaces.flatMap { it.functions }.filter { it[Slot.BODY] != IrTree.NONE && !it.isAbstract && it[Slot.DISPATCH_RECEIVER] != IrTree.NONE }
            .mapNotNull { types.resolver.implementation(type, it) }
            .filter { implementation -> implementation.owner?.let(types::ownership) == Ownership.NONE }.distinct()
    }

    fun checkOverride(function: Declaration) {
        if (function.kind != NodeKind.FUNCTION) return
        val own = contracts.of(function)
        for (base in types.resolver.overridden(function)) {
            val expected = contracts.of(base)
            for ((index, demand) in own.demands.withIndex()) {
                val wanted = expected.demands.getOrNull(index) ?: continue
                if (!isCompatible(demand.mode, wanted.mode) || demand.lambda == null && wanted.lambda != null) {
                    report(function, "treats `${demand.name}` differently than ${expected.name}, which it overrides", "Use the same annotations as the overridden function.")
                }
            }
            val isGeneric = expected.result == Mode.ORDINARY && own.result == Mode.OWNED && types.of(base.scope, base[Slot.TYPE]).name == "a type parameter"
            if (own.result != expected.result && !isGeneric) report(function, "treats its result differently than ${expected.name}, which it overrides", "Use the same annotations as the overridden function.")
        }
    }

    private fun isCompatible(own: Mode, base: Mode): Boolean = when (base) {
        Mode.ORDINARY, Mode.RECEIVER -> true
        Mode.SHARED -> own == Mode.SHARED
        Mode.EXCLUSIVE -> own.isBorrow
        Mode.OWNED -> own == Mode.OWNED
    }

    private fun report(declaration: Declaration, text: String, advice: String) {
        val lines = declaration.source.lines
        val offset = maxOf(declaration[Slot.START_OFFSET], 0)
        violations.report(Site(lines.path, lines.line(offset), lines.column(offset), TraceName.of(declaration)), text, advice = advice)
    }
}
