package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.ConstKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeOperator
import gg.sona.sora.klib.VariableFlags
import gg.sona.sora.lower.ownership.Step

internal class ExpressionTranslator(private val translation: Translation) {
    private val tree = translation.tree
    private val types = translation.types

    fun translate(node: Int): Step {
        val site = translation.site(node)
        return when (tree.kind(node)) {
            NodeKind.CONST -> constant(node)
            NodeKind.GET_VALUE -> translation.read(tree[node, Slot.SYMBOL], site)?.let { Step.Read(site, it) } ?: Step.Plain(site)
            NodeKind.SET_VALUE -> {
                val value = translate(tree[node, Slot.VALUE])
                translation.read(tree[node, Slot.SYMBOL], site)?.let { Step.Assign(site, it, value) } ?: Step.Kept(site, listOf(value), "a variable")
            }
            NodeKind.BLOCK_BODY, NodeKind.BLOCK, NodeKind.COMPOSITE -> Step.Block(site, statements(node))
            NodeKind.RETURNABLE_BLOCK -> Step.Labeled(site, translation.label(tree[node, Slot.SYMBOL]), Step.Block(site, statements(node)))
            NodeKind.INLINED_FUNCTION_BLOCK -> translation.inlined(node) { Step.Block(site, statements(node)) }
            NodeKind.CALL, NodeKind.CONSTRUCTOR_CALL -> translation.calls.call(node)
            NodeKind.DELEGATING_CONSTRUCTOR_CALL, NodeKind.ENUM_CONSTRUCTOR_CALL -> translation.calls.delegate(node)
            NodeKind.INSTANCE_INITIALIZER_CALL -> translation.functions.initializers(node)
            NodeKind.GET_FIELD -> translation.calls.readField(node)
            NodeKind.SET_FIELD -> translation.calls.writeField(node)
            NodeKind.GET_OBJECT -> Step.Singleton(site, translation.type(node))
            NodeKind.GET_CLASS -> Step.Plain(site, listOf(translate(tree[node, Slot.VALUE])))
            NodeKind.STRING_CONCATENATION -> Step.Plain(site, children(node, Slot.ARGUMENTS), canThrow = true)
            NodeKind.RICH_FUNCTION_REFERENCE -> translation.functions.lambda(node)
            NodeKind.RICH_PROPERTY_REFERENCE -> Step.Kept(site, children(node, Slot.ARGUMENTS), "a property reference")
            NodeKind.VARARG -> Step.Kept(site, children(node, Slot.ELEMENTS), "an array")
            NodeKind.SPREAD -> translate(tree[node, Slot.VALUE])
            NodeKind.TYPE_OPERATOR -> convert(node)
            NodeKind.THROW -> Step.Throw(site, translate(tree[node, Slot.VALUE]), supertypes(tree[node, Slot.VALUE]))
            NodeKind.RETURN -> Step.Jump(site, translation.label(tree[node, Slot.SYMBOL]), translate(tree[node, Slot.VALUE]))
            NodeKind.BREAK -> Step.Jump(site, translation.loop(tree[node, Slot.LOOP_ID]).first, null)
            NodeKind.CONTINUE -> Step.Jump(site, translation.loop(tree[node, Slot.LOOP_ID]).second, null)
            NodeKind.WHILE, NodeKind.DO_WHILE -> loop(node)
            NodeKind.WHEN -> Step.Choice(site, buildList {
                tree.forEachChild(node, Slot.BRANCHES) { add(Step.Branch(translate(tree[it, Slot.CONDITION]), translate(tree[it, Slot.VALUE]))) }
            })
            NodeKind.TRY -> attempt(node)
            NodeKind.VARIABLE -> declare(node)
            NodeKind.FUNCTION, NodeKind.CLASS -> translation.functions.nested(node)
            else -> Step.Plain(site)
        }
    }

    fun children(node: Int, slot: Int): List<Step> = buildList { tree.forEachChild(node, slot) { add(translate(it)) } }

    private fun statements(node: Int): List<Step> = buildList { tree.forEachChild(node, Slot.STATEMENTS) { statement(it, this) } }

    private fun statement(node: Int, steps: MutableList<Step>) {
        when (tree.kind(node)) {
            NodeKind.COMPOSITE -> tree.forEachChild(node, Slot.STATEMENTS) { statement(it, steps) }
            NodeKind.LOCAL_DELEGATED_PROPERTY -> {
                if (tree[node, Slot.DELEGATE_VARIABLE] != IrTree.NONE) steps += declare(tree[node, Slot.DELEGATE_VARIABLE])
                for (slot in ACCESSORS) if (tree[node, slot] != IrTree.NONE) steps += translation.functions.nested(tree[node, slot])
            }
            else -> steps += translate(node)
        }
    }

    private fun constant(node: Int): Step {
        val site = translation.site(node)
        return when (ConstKind.entries[tree[node, Slot.CONST_KIND]]) {
            ConstKind.NULL -> Step.Null(site)
            ConstKind.BOOLEAN -> Step.Truth(site, tree[node, Slot.CONST_LOW] != 0)
            else -> Step.Plain(site)
        }
    }

    private fun convert(node: Int): Step {
        val value = translate(tree[node, Slot.VALUE])
        return when (TypeOperator.entries[tree[node, Slot.OPERATOR]]) {
            TypeOperator.INSTANCEOF, TypeOperator.NOT_INSTANCEOF, TypeOperator.IMPLICIT_COERCION_TO_UNIT -> Step.Plain(value.site, listOf(value))
            TypeOperator.SAFE_CAST -> Step.Uncertain(value.site, value)
            else -> value
        }
    }

    private fun declare(node: Int): Step {
        val origin = tree[node, Slot.ORIGIN].takeIf { it != IrTree.NONE }?.let(translation.source::string)
        val initial = tree[node, Slot.INITIAL_VALUE]
        val value = if (initial == IrTree.NONE) null else translate(initial)
        val isNamed = origin == DEFINED
        val isMutable = VariableFlags(tree[node, Slot.FLAGS]).isVar || value == null
        val variable = translation.declare(tree, node, if (isNamed) translation.name(tree, node) else null, isMutable)
        return Step.Declare(translation.site(node), variable, value, isNamed)
    }

    private fun loop(node: Int): Step {
        val (exit, next) = translation.loop(tree[node, Slot.LOOP_ID])
        val testsFirst = tree.kind(node) == NodeKind.WHILE
        val early = if (testsFirst) translate(tree[node, Slot.CONDITION]) else null
        val body = tree[node, Slot.LOOP_BODY].takeIf { it != IrTree.NONE }?.let(::translate)
        return Step.Loop(translation.site(node), exit, next, early ?: translate(tree[node, Slot.CONDITION]), body, testsFirst)
    }

    private fun attempt(node: Int): Step {
        val body = translate(tree[node, Slot.VALUE])
        val handlers = buildList {
            tree.forEachChild(node, Slot.CATCHES) {
                val parameter = tree[it, Slot.CATCH_PARAMETER]
                val variable = translation.declare(tree, parameter, translation.name(tree, parameter))
                add(Step.Handler(variable, types.name(translation.scope, tree[parameter, Slot.TYPE]), translate(tree[it, Slot.VALUE])))
            }
        }
        val finalizer = tree[node, Slot.FINALLY].takeIf { it != IrTree.NONE }?.let(::translate)
        return Step.Attempt(translation.site(node), body, handlers, finalizer)
    }

    private fun supertypes(node: Int): Set<String> {
        val type = types.classOf(translation.scope, tree[node, Slot.TYPE]) ?: return setOf("kotlin/Throwable")
        return types.resolver.ancestors(type).mapTo(HashSet()) { it.name }
    }

    fun symbol(node: Int): SymbolReference = SymbolReference(tree[node, Slot.SYMBOL])

    private companion object {
        const val DEFINED = "DEFINED"
        val ACCESSORS = intArrayOf(Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)
    }
}
