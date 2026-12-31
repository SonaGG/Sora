package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.Resolver
import gg.sona.sora.lower.Scope
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.ownership.CheckedFunction
import gg.sona.sora.lower.ownership.ForbiddenOwnershipException
import gg.sona.sora.lower.ownership.FunctionRules
import gg.sona.sora.lower.ownership.Label
import gg.sona.sora.lower.ownership.Mode
import gg.sona.sora.lower.ownership.Spot
import gg.sona.sora.lower.ownership.Step
import gg.sona.sora.lower.ownership.Violations

internal class OwnershipCheck(private val libraries: List<Library>, private val resolver: Resolver, private val checksAll: Boolean = false) {
    private val types = TypeFacts(resolver)
    private val contracts = Contracts(types)
    private val violations = Violations()
    private val closers = Closers()
    val emptying = HashSet<Declaration>()
    private val classes = ClassRules(types, contracts, violations)

    fun run(): ClosingPlan {
        if (!isAvailable()) return ClosingPlan.NONE
        MarkedFiles(libraries, types, contracts, checksAll).declarations.forEach(::check)
        val decisions = violations.closings.resolve()
        if (!violations.isEmpty) throw ForbiddenOwnershipException(violations.messages)
        return ClosingPlan(decisions.owners.associateWith(closers.owners::getValue), decisions, decisions.replaced.associateWith(closers.fields::getValue))
    }

    private fun isAvailable(): Boolean = try {
        resolver.classNamed(OwnershipNames.PACKAGE, "Owned")
        true
    } catch (_: UnresolvedSymbolException) {
        false
    }

    private fun check(declaration: Declaration) {
        when (declaration.kind) {
            NodeKind.CLASS -> {
                types.threads.declare(declaration)
                classes.check(declaration)
                declaration.members.forEach(::check)
            }
            NodeKind.PROPERTY, NodeKind.ENUM_ENTRY -> declaration.members.forEach(::check)
            NodeKind.FIELD -> if (declaration.field.isStatic && declaration[Slot.INITIALIZER] != IrTree.NONE) checkInitializer(declaration)
            NodeKind.FUNCTION, NodeKind.CONSTRUCTOR -> checkFunction(declaration)
            else -> Unit
        }
    }

    private fun checkFunction(function: Declaration) {
        classes.checkOverride(function)
        val translation = Translation(types, contracts, Scope(function.source), function, closers = closers)
        if (!translation.functions.isChecked(function)) return
        val rules = FunctionRules(translation.functions.translate(function), violations)
        rules.check()
        if (rules.emptiesSelf) emptying += function
    }

    private fun checkInitializer(field: Declaration) {
        val translation = Translation(types, contracts, Scope(field.source), field.parent ?: field, closers = closers)
        val value = translation.initializer(field[Slot.INITIALIZER], field[Slot.START_OFFSET])
        val type = types.of(field.scope, field[Slot.TYPE])
        val step = Step.WriteField(value.site, null, translation.calls.describe(field), type, value)
        FunctionRules(CheckedFunction(field.name, value.site, null, emptyList(), Mode.ORDINARY, type, Label(), step), violations).check()
    }
}
