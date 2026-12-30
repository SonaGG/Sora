package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.TraceName
import gg.sona.sora.lower.ownership.CheckedFunction
import gg.sona.sora.lower.ownership.Contract
import gg.sona.sora.lower.ownership.Mode
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.SelfFacts
import gg.sona.sora.lower.ownership.SelfField
import gg.sona.sora.lower.ownership.SelfRole
import gg.sona.sora.lower.ownership.Step
import gg.sona.sora.lower.ownership.Variable

internal class FunctionTranslator(private val translation: Translation) {
    private val tree = translation.tree
    private val types = translation.types
    private val contracts = translation.contracts

    fun translate(function: Declaration): CheckedFunction = translation.within(TraceName.of(function)) {
        types.threads.declare(function)
        generateSequence(function.owner, Declaration::owner).forEach(types.threads::declare)
        val contract = contracts.of(function)
        val wasRepeated = translation.isRepeated
        translation.isRepeated = function.kind == NodeKind.FUNCTION && function.function.isTailrec
        val self = self(function, contract)
        val parameters = ArrayList<Pair<Variable, Mode>>()
        val defaults = ArrayList<Step>()
        function.parameters.forEachIndexed { index, parameter ->
            if (parameter == function[Slot.DISPATCH_RECEIVER] && (self != null || function.kind != NodeKind.CONSTRUCTOR)) return@forEachIndexed
            val demand = contract.demands[index]
            val name = if (parameter == function[Slot.EXTENSION_RECEIVER]) "this" else translation.name(function.tree, parameter)
            val variable = translation.declare(function.tree, parameter, name, isOwner = demand.mode == Mode.OWNED)
            parameters += variable to demand.mode
            if (demand.lambda != null) variable.received = demand.received
            val initializer = function.tree[parameter, Slot.INITIALIZER]
            if (initializer != IrTree.NONE) {
                val value = translation.initializer(initializer, function.tree[parameter, Slot.START_OFFSET])
                defaults += Step.Call(value.site, Contract(contract.name, listOf(demand), Mode.ORDINARY), listOf(value), types.ofClass(types.resolver.classNamed("kotlin", "Unit")))
            }
        }
        val site = translation.site(function.tree, function.node)
        val end = translation.end(function.tree, function.node)
        val body = Step.Block(site, optional(defaults) + translation.statements(function))
        translation.isRepeated = wasRepeated
        CheckedFunction(TraceName.of(function), site, self, parameters, contract.result, types.of(translation.scope, function[Slot.TYPE]), translation.label(function[Slot.SYMBOL]), body, end)
    }

    private fun optional(defaults: List<Step>): List<Step> = defaults.map { Step.Choice(it.site, listOf(Step.Branch(Step.Plain(it.site), it))) }

    private fun self(function: Declaration, contract: Contract): SelfFacts? {
        val owner = function.owner ?: return null
        val receiver = function[Slot.DISPATCH_RECEIVER]
        val isConstructor = function.kind == NodeKind.CONSTRUCTOR
        val ownership = types.ownership(owner)
        if (ownership == Ownership.NONE || !isConstructor && receiver == IrTree.NONE) return null
        val variables = ArrayList<Variable>()
        if (!isConstructor) variables += translation.declare(function.tree, receiver, "this")
        if (owner[Slot.THIS_RECEIVER] != IrTree.NONE) variables += translation.declare(owner.tree, owner[Slot.THIS_RECEIVER], "this")
        val role = when {
            isConstructor -> if (function.function.isPrimary || callsBase(function, owner)) SelfRole.CONSTRUCTOR else SelfRole.WRITER
            contract.isClosing -> SelfRole.CLOSER
            contract.demands.first().mode == Mode.OWNED -> SelfRole.CONSUMER
            contract.demands.first().mode == Mode.EXCLUSIVE -> SelfRole.WRITER
            else -> SelfRole.READER
        }
        val fields = if (ownership != Ownership.OWNED) emptyList() else owner.fields.mapNotNull { field ->
            val type = types.of(field.scope, field[Slot.TYPE])
            if (type.isOwned) SelfField(translation.calls.describe(field).name, type, if (role == SelfRole.CONSTRUCTOR) translation.owner(field.tree, field.node, type) else null) else null
        }
        val base = types.resolver.superclass(owner)?.takeIf { types.ownership(it) == Ownership.OWNED && it.functions.any(contracts::isClosing) }
        val constructed = if (!isConstructor || ownership != Ownership.OWNED) null else if (role == SelfRole.CONSTRUCTOR) base else owner
        return SelfFacts(variables, types.ofClass(owner), role, fields, base != null, constructed?.let { translation.constructed(function, it) })
    }

    private fun callsBase(function: Declaration, owner: Declaration): Boolean {
        val body = translation.source.file.statementBody(function[Slot.BODY], function[Slot.START_OFFSET], IrDecoder(tree))
        tree.forEachChild(body, Slot.STATEMENTS) {
            if (tree.kind(it) == NodeKind.DELEGATING_CONSTRUCTOR_CALL) return translation.resolve(it)?.owner !== owner
        }
        return true
    }

    fun initializers(node: Int): Step {
        val site = translation.site(node)
        val owner = translation.resolve(node) ?: return Step.Plain(site)
        if (types.ownership(owner) == Ownership.NONE && owner[Slot.THIS_RECEIVER] != IrTree.NONE) translation.declare(owner.tree, owner[Slot.THIS_RECEIVER], "this")
        val steps = owner.members.flatMap { if (it.kind == NodeKind.PROPERTY) it.members else listOf(it) }.mapNotNull { initializer(it, owner) }
        return Step.Block(site, steps)
    }

    private fun initializer(member: Declaration, owner: Declaration): Step? {
        if (member.kind == NodeKind.ANONYMOUS_INITIALIZER) return translation.statements(member)
        if (member.kind != NodeKind.FIELD || member.field.isStatic || member[Slot.INITIALIZER] == IrTree.NONE) return null
        val value = translation.initializer(member[Slot.INITIALIZER], member[Slot.START_OFFSET])
        val self = translation.read(owner.tree[owner[Slot.THIS_RECEIVER], Slot.SYMBOL], value.site)?.let { Step.Read(value.site, it) }
        return Step.WriteField(value.site, self ?: Step.Plain(value.site), translation.calls.describe(member), types.of(member.scope, member[Slot.TYPE]), value)
    }

    fun lambda(node: Int): Step {
        val site = translation.site(node)
        val bound = translation.expressions.children(node, Slot.ARGUMENTS)
        val function = tree[node, Slot.INVOKE_FUNCTION]
        return translation.lambda { scope ->
            val declaration = translation.scope.declare(tree, function)
            types.threads.declare(declaration)
            val parameters = declaration.parameters.map { translation.declare(tree, it, translation.name(tree, it)) }
            val body = if (tree[function, Slot.BODY] == IrTree.NONE) Step.Plain(site) else translation.statements(tree[function, Slot.BODY], tree[function, Slot.START_OFFSET])
            Step.Lambda(site, parameters, translation.label(tree[function, Slot.SYMBOL]), types.of(translation.scope, tree[function, Slot.TYPE]), bound, scope.captures, body)
        }
    }

    fun nested(node: Int): Step {
        val declaration = translation.scope.declare(tree, node)
        val functions = if (declaration.kind == NodeKind.CLASS) functionsOf(declaration) else listOf(declaration)
        return translation.lambda { scope ->
            val step = Step.Nested(translation.site(node), functions.filter(::isChecked).map(::translate))
            if (declaration.kind == NodeKind.FUNCTION) translation.hide(tree[node, Slot.SYMBOL], scope.captures)
            step
        }
    }

    private fun functionsOf(type: Declaration): List<Declaration> = type.members.flatMap { member ->
        when (member.kind) {
            NodeKind.PROPERTY -> member.members.filter { it.kind == NodeKind.FUNCTION }
            NodeKind.FUNCTION, NodeKind.CONSTRUCTOR -> listOf(member)
            NodeKind.CLASS -> functionsOf(member)
            else -> emptyList()
        }
    }

    fun isChecked(function: Declaration): Boolean = when {
        function.isSynthetic || function[Slot.BODY] == IrTree.NONE || contracts.isTrusted(function) || contracts.isExpanded(function) -> false
        function.kind == NodeKind.CONSTRUCTOR -> true
        else -> function.kind == NodeKind.FUNCTION && !translation.calls.isDefaultAccessor(function) && !translation.calls.isDataMember(function)
    }
}
