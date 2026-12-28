package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class ConstantFolding(private val context: LoweringContext, private val function: FunctionLowering) {
    private val program = context.program
    private val tree = context.tree

    fun lower(node: Int, callee: Declaration): Int? {
        val receiver = tree[node, Slot.ARGUMENTS]
        val text = when (callee.name) {
            ENUM_NAME -> if (tree.kind(receiver) == NodeKind.GET_ENUM_VALUE) context.resolve(receiver).simpleName else null
            CALLABLE_NAME -> if (InlineLambda.isLambda(tree, receiver)) return callableName(receiver) else null
            TRIM_INDENT -> text(receiver)?.trimIndent()
            TRIM_MARGIN -> text(receiver)?.let { value -> margin(tree.next(receiver))?.let(value::trimMargin) }
            else -> null
        }
        return text?.let(::constant)
    }

    fun text(node: Int): String? = when {
        tree.kind(node) == NodeKind.STRING_CONCATENATION -> concatenation(node)
        program.types.className(context.scope, tree[node, Slot.TYPE]) in UNSIGNED -> null
        else -> ConstantValue.of(context.source, tree, node)?.text(context.source)
    }

    private fun concatenation(node: Int): String? = buildString {
        tree.forEachChild(node, Slot.ARGUMENTS) { append(text(it) ?: return null) }
    }

    private fun callableName(reference: Int): Int {
        if (function.references.bound(reference) == null) return Flow.NONE
        return constant(function.references.name(reference))
    }

    private fun margin(node: Int): String? {
        if (node == Flow.NONE || tree.kind(node) == NodeKind.MISSING) return DEFAULT_MARGIN
        return text(node)?.takeIf(String::isNotBlank)
    }

    private fun constant(text: String): Int = context.builder.objectAddress(program.string(text))

    private companion object {
        val UNSIGNED = setOf("kotlin/UByte", "kotlin/UShort", "kotlin/UInt", "kotlin/ULong")
        const val ENUM_NAME = "kotlin/Enum.name.<get-name>"
        const val CALLABLE_NAME = "kotlin.reflect/KCallable.name.<get-name>"
        const val TRIM_INDENT = "kotlin.text/trimIndent"
        const val TRIM_MARGIN = "kotlin.text/trimMargin"
        const val DEFAULT_MARGIN = "|"
    }
}
