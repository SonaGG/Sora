package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.PropertyFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.lower.Annotations
import gg.sona.sora.lower.Declaration
import gg.sona.sora.lower.Scope
import gg.sona.sora.lower.TypeInference
import gg.sona.sora.lower.ownership.Contract
import gg.sona.sora.lower.ownership.Field
import gg.sona.sora.lower.ownership.Mode
import gg.sona.sora.lower.ownership.Ownership
import gg.sona.sora.lower.ownership.Step
import gg.sona.sora.lower.ownership.ValueType
import gg.sona.sora.lower.ownership.Variable

internal class CallTranslator(private val translation: Translation) {
    private val tree = translation.tree
    private val types = translation.types
    private val contracts = translation.contracts

    fun call(node: Int): Step {
        val site = translation.site(node)
        val name = translation.source.name(SymbolReference(tree[node, Slot.SYMBOL]))
        if (name == CONTRACT) return Step.Plain(site)
        if (name == NO_BRANCH) return Step.Never(site)
        if (name.startsWith(BUILTIN)) return builtin(name.removePrefix(BUILTIN), node)
        if (name == NOT) return Step.Not(site, translation.expressions.translate(tree[node, Slot.ARGUMENTS]))
        translation.readHidden(tree[node, Slot.SYMBOL], site)
        val callee = translation.resolve(node) ?: return Step.Kept(site, arguments(node), "an unknown function")
        if (callee.isSynthetic) return arguments(node).let { Step.Invoke(site, it.first(), it.drop(1)) }
        if (callee.owner?.name in PRIMITIVES) return Step.Plain(site, arguments(node))
        accessor(node, callee)?.let { return it }
        val requirements = requirements(node, callee)
        val step = if (isEntered(node, callee)) enter(node, callee) else plainCall(node, callee)
        return if (requirements.isEmpty()) step else Step.Block(site, requirements + step)
    }

    private fun arguments(node: Int): List<Step> = translation.expressions.children(node, Slot.ARGUMENTS)

    private fun nodes(node: Int): List<Int> = buildList { tree.forEachChild(node, Slot.ARGUMENTS, ::add) }

    private fun plainCall(node: Int, callee: Declaration): Step {
        val arguments = nodes(node).map { if (tree.kind(it) == NodeKind.MISSING) null else translation.expressions.translate(it) }
        val isSuper = tree.kind(node) == NodeKind.CALL && tree[node, Slot.SUPER] != IrTree.NONE
        val contract = contracts.of(callee)
        val type = translation.type(node)
        return Step.Call(translation.site(node), contract, arguments, type, slots(node, arguments, contract, type), isSuper)
    }

    private fun slots(node: Int, arguments: List<Step?>, contract: Contract, type: ValueType): List<Variable> = nodes(node).mapIndexed { index, argument ->
        val step = arguments[index]
        val isHeld = step != null && step !is Step.Read && !contract.isClosing && contract.demands.getOrNull(index)?.mode == Mode.OWNED
        if (isHeld) translation.slot(node, argument) else Variable(null, type, translation.site(node))
    }

    private fun builtin(name: String, node: Int): Step {
        val site = translation.site(node)
        val nodes = nodes(node)
        return when {
            name == "CHECK_NOT_NULL" -> Step.NotNull(site, translation.expressions.translate(nodes.single()))
            name in EQUALITIES && nodes.any(::isNull) -> Step.IsNull(site, translation.expressions.translate(nodes.firstOrNull { !isNull(it) } ?: nodes.first()))
            types.isNothing(translation.scope, tree[node, Slot.TYPE]) -> Step.Never(site)
            else -> Step.Plain(site, nodes.map(translation.expressions::translate), canThrow = name in EQUALITIES)
        }
    }

    private fun isNull(node: Int): Boolean = tree.kind(node) == NodeKind.CONST && tree[node, Slot.CONST_KIND] == 0

    private fun accessor(node: Int, callee: Declaration): Step? {
        val property = callee.parent?.takeIf { it.kind == NodeKind.PROPERTY } ?: return null
        if (callee.isVirtual || !isDefaultAccessor(callee)) return null
        val field = property.members.firstOrNull { it.kind == NodeKind.FIELD } ?: return null
        val arguments = arguments(node)
        val receiver = if (callee[Slot.DISPATCH_RECEIVER] == IrTree.NONE) null else arguments.first()
        val site = translation.site(node)
        if (callee.node == property[Slot.GETTER_FUNCTION]) return Step.ReadField(site, receiver, describe(field), translation.type(node))
        return Step.WriteField(site, receiver, describe(field), types.of(field.scope, field[Slot.TYPE]), arguments.last(), translation.spot(node), translation.isReplaceable(node, field))
    }

    fun readField(node: Int): Step {
        val site = translation.site(node)
        val field = translation.resolve(node) ?: return Step.Plain(site)
        return Step.ReadField(site, receiver(node), describe(field), translation.type(node))
    }

    fun writeField(node: Int): Step {
        val site = translation.site(node)
        val value = translation.expressions.translate(tree[node, Slot.VALUE])
        val field = translation.resolve(node) ?: return Step.Kept(site, listOf(value), "a field")
        return Step.WriteField(site, receiver(node), describe(field), types.of(field.scope, field[Slot.TYPE]), value, translation.spot(node), translation.isReplaceable(node, field))
    }

    private fun receiver(node: Int): Step? = tree[node, Slot.RECEIVER].takeIf { it != IrTree.NONE }?.let(translation.expressions::translate)

    fun describe(field: Declaration): Field {
        val property = field.parent?.takeIf { it.kind == NodeKind.PROPERTY }
        val owner = field.owner
        val isMutable = property != null && PropertyFlags(property[Slot.FLAGS]).isVar
        val name = (property ?: field).simpleName
        val isStatic = field.field.isStatic || owner?.classFlags?.kind in OBJECTS
        return Field(name, owner?.name?.substringBefore('#')?.replace('/', '.').orEmpty(), owner?.let(types::ownership) ?: Ownership.NONE, isStatic, isMutable, owner != null && isExclusive(owner, name))
    }

    private fun isExclusive(owner: Declaration, name: String): Boolean = owner.members.any { constructor ->
        constructor.kind == NodeKind.CONSTRUCTOR && constructor.parameters.any {
            constructor.source.string(constructor.tree[it, Slot.NAME]) == name && Annotations.has(constructor, it, OwnershipNames.EXCLUSIVE)
        }
    }

    fun delegate(node: Int): Step {
        val callee = translation.resolve(node) ?: return Step.Kept(translation.site(node), arguments(node), "an unknown constructor")
        val contract = contracts.of(callee)
        val arguments = nodes(node).map { if (tree.kind(it) == NodeKind.MISSING) null else translation.expressions.translate(it) }
        return Step.Call(translation.site(node), Contract(contract.name, contract.demands, Mode.ORDINARY), arguments, UNIT, slots(node, arguments, contract, UNIT))
    }

    private fun requirements(node: Int, callee: Declaration): List<Step> {
        if (callee.kind != NodeKind.FUNCTION) return emptyList()
        val block = tree[node, Slot.TYPE_ARGUMENTS]
        return callee.typeParameters.flatMapIndexed { index, parameter ->
            val name = callee.source.string(callee.tree[parameter, Slot.NAME])
            val needed = listOf(OwnershipNames.SEND, OwnershipNames.SYNC).filter { Annotations.has(callee, parameter, it) }
            needed.map { Step.Require(translation.site(node), types.of(translation.scope, tree.element(block, index)), name, it == OwnershipNames.SEND) }
        }
    }

    private fun isEntered(node: Int, callee: Declaration): Boolean {
        if (callee.kind != NodeKind.FUNCTION || !callee.function.isInline || callee[Slot.BODY] == IrTree.NONE || contracts.has(callee, OwnershipNames.TRUSTED)) return false
        if (contracts.isExpanded(callee)) return true
        val demands = contracts.of(callee).demands
        return nodes(node).withIndex().any { (index, argument) ->
            demands[index].mode in UNKNOWN && tree.kind(argument) != NodeKind.MISSING && translation.type(argument).ownership != Ownership.NONE
        }
    }

    private fun enter(node: Int, callee: Declaration): Step {
        val site = translation.site(node)
        val inference = TypeInference(translation.scope, container = null)
        val arguments = callee.typeParameters.withIndex().associate { (index, parameter) ->
            callee.tree[parameter, Slot.SYMBOL] to inference.argument(tree, node, callee, index, isReified = true)
        }
        val scope = Scope(callee.source, arguments, caller = translation.scope)
        val inner = Translation(types, contracts, scope, callee, site)
        val nodes = nodes(node)
        val demands = contracts.of(callee).demands
        val steps = ArrayList<Step>()
        val agreed = callee.parameters.mapIndexed { index, parameter ->
            val argument = nodes.getOrNull(index)?.takeIf { tree.kind(it) != NodeKind.MISSING }
            val value = if (argument != null) translation.expressions.translate(argument) else default(inner, callee, parameter)
            val variable = inner.declare(callee.tree, parameter, null)
            steps += Step.Declare(site, variable, value, moves = false)
            variable to demands[index]
        }
        if (agreed.any { it.second.mode.isBorrow }) steps += Step.Agree(site, contracts.of(callee).name, agreed)
        steps += Step.Labeled(site, inner.label(callee[Slot.SYMBOL]), inner.statements(callee))
        return Step.Block(site, steps)
    }

    private fun default(inner: Translation, callee: Declaration, parameter: Int): Step? {
        val initializer = callee.tree[parameter, Slot.INITIALIZER]
        return if (initializer == IrTree.NONE) null else inner.initializer(initializer, callee.tree[parameter, Slot.START_OFFSET])
    }

    fun isDefaultAccessor(function: Declaration): Boolean = origin(function) == "DEFAULT_PROPERTY_ACCESSOR"

    fun isDataMember(function: Declaration): Boolean = origin(function) == "GENERATED_DATA_CLASS_MEMBER"

    private fun origin(function: Declaration): String? = function[Slot.ORIGIN].takeIf { it != IrTree.NONE }?.let(function.source::string)

    private companion object {
        const val BUILTIN = "kotlin.internal.ir/"
        const val CONTRACT = "kotlin.contracts/contract"
        const val NO_BRANCH = "kotlin.internal/throwNoWhenBranchMatchedException"
        const val NOT = "kotlin/Boolean.not"
        val OBJECTS = setOf(ClassKind.OBJECT, ClassKind.COMPANION_OBJECT)
        val UNKNOWN = setOf(Mode.ORDINARY, Mode.RECEIVER)
        val EQUALITIES = setOf("EQEQ", "EQEQEQ")
        val UNIT = ValueType("kotlin/Unit", Ownership.NONE)
        val PRIMITIVES = setOf(
            "kotlin/Boolean", "kotlin/Byte", "kotlin/Short", "kotlin/Int", "kotlin/Long", "kotlin/Char", "kotlin/Float", "kotlin/Double",
            "kotlin/UByte", "kotlin/UShort", "kotlin/UInt", "kotlin/ULong",
        )
    }
}
