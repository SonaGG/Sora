package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class Mangler(private val resolver: Resolver) {
    private val objective = ObjectiveMangler(resolver)

    fun prefix(type: Declaration): String {
        var position = OWNER_POSITION
        val parts = ArrayList<String>()
        for (container in LocalContainers.of(type, resolver)) {
            parts.add(prefix(container, position + 1))
            if (container.kind != NodeKind.ANONYMOUS_INITIALIZER) position++
        }
        return parts.asReversed().joinToString("")
    }

    fun signature(function: Declaration): String = described(function) ?: objective.signature(function) ?: compute(function)

    fun propertyName(property: Declaration): String = SIGNATURE_MARKS.replace(propertySignature(property), "").replace(EMPTY_ELEMENTS, "")

    fun typeArguments(type: Declaration): Map<Declaration, List<String>> {
        val result = LinkedHashMap<Declaration, List<String>>()
        val containers = listOf(null) + containers(type)

        fun visit(current: Declaration) {
            val tree = IrTree(64)
            val block = current[Slot.SUPER_TYPES]
            val supertypes = resolver.supertypes(current)
            if (current.isSynthetic) return
            val names = TypeMangler(this, resolver, current.scope)
            supertypes.forEachIndexed { index, supertype ->
                val node = current.source.file.type(current.tree.element(block, index), IrDecoder(tree))
                val own = result[current]
                result.putIfAbsent(supertype, names.arguments(tree, node) { symbol ->
                    val position = if (own == null) -1 else parameterIndex(current, symbol.code)
                    own?.getOrNull(position) ?: TypeMangler.reference(symbol, containers)
                })
                visit(supertype)
            }
        }
        visit(type)
        return result
    }

    fun substitute(function: Declaration, arguments: Map<Declaration, List<String>>): String {
        val owner = function.owner ?: return signature(function)
        val provided = arguments[owner] ?: return signature(function)
        return PARAMETER.replace(signature(function)) { match ->
            val argument = argument(owner, provided, match.groupValues[1].toInt(), match.groupValues[2].toInt()) ?: match.value
            if (match.groupValues[3].isNotEmpty() && !argument.endsWith('?')) "$argument?" else argument
        }
    }

    private fun argument(owner: Declaration, arguments: List<String>, position: Int, index: Int): String? {
        if (position < OWNER_POSITION) return null
        val types = generateSequence(owner) { if (it.classFlags.isInner) it.owner else null }.toList()
        val skipped = position - OWNER_POSITION
        if (skipped >= types.size) return null
        return arguments.getOrNull(types.take(skipped).sumOf { it.typeParameters.size } + index)
    }

    private fun prefix(container: Declaration, position: Int): String = when (container.kind) {
        NodeKind.FUNCTION, NodeKind.CONSTRUCTOR -> shifted(signature(container), position)
        NodeKind.FIELD -> {
            val property = container.parent?.takeIf { it.kind == NodeKind.PROPERTY }
            if (property == null) "" else shifted(propertySignature(property), position)
        }
        else -> ""
    }

    private fun shifted(signature: String, position: Int): String =
        PARAMETER.replace(signature) { "${it.groupValues[1].toInt() + position}:${it.groupValues[2]}${it.groupValues[3]}" }

    private fun described(declaration: Declaration): String? {
        if (declaration.isSynthetic) return null
        val tree = IrTree(64)
        val file = declaration.source.file
        var node = file.signature(declaration.symbol.signature, IrDecoder(tree))
        if (tree.kind(node) == NodeKind.COMPOSITE_SIGNATURE) node = file.signature(tree[node, Slot.INNER], IrDecoder(tree))
        val isNamed = tree.kind(node) == NodeKind.COMMON_SIGNATURE || tree.kind(node) == NodeKind.ACCESSOR_SIGNATURE
        return if (isNamed) file.signatureDescription(tree[node, Slot.DEBUG_INFO]) else null
    }

    private fun compute(function: Declaration): String = buildString {
        if (function.isSynthetic) {
            append("invoke(")
            function.parameters.drop(1).indices.joinTo(this, ";") { "1:$it" }
            append("){}")
            return@buildString
        }
        append(function.simpleName)
        val isStatic = function.kind == NodeKind.FUNCTION && function[Slot.DISPATCH_RECEIVER] == IrTree.NONE
        if (isStatic) append(STATIC_MARK)
        val types = TypeMangler(this@Mangler, resolver, function.scope)
        val containers = containers(function)
        append(receivers(function, types, containers))
        append('(').append(parameters(function, Slot.PARAMETERS, types, containers)).append(')')
        append(typeParameters(function, types, containers))
    }

    private fun propertySignature(property: Declaration): String = described(property) ?: computeProperty(property)

    private fun computeProperty(property: Declaration): String = buildString {
        val accessor = property.members.firstOrNull { it.kind == NodeKind.FUNCTION }
            ?: throw UnsupportedFeatureException("Local class in a property without accessors")
        if (accessor[Slot.DISPATCH_RECEIVER] == IrTree.NONE) append(STATIC_MARK)
        val types = TypeMangler(this@Mangler, resolver, accessor.scope)
        val containers = containers(accessor)
        append(receivers(accessor, types, containers))
        append(typeParameters(accessor, types, containers))
        append(property.simpleName)
    }

    private fun receivers(function: Declaration, types: TypeMangler, containers: List<Declaration?>): String = buildString {
        parameters(function, Slot.CONTEXT_PARAMETERS, types, containers).takeIf { it.isNotEmpty() }?.let { append("($it)") }
        val receiver = function[Slot.EXTENSION_RECEIVER]
        if (receiver != IrTree.NONE) append('@').append(types.name(function.tree[receiver, Slot.TYPE], containers))
    }

    private fun typeParameters(function: Declaration, types: TypeMangler, containers: List<Declaration?>): String =
        function.typeParameters.withIndex().joinToString(";", "{", "}") { (index, parameter) ->
            val bounds = function.tree[parameter, Slot.SUPER_TYPES]
            List(function.tree.count(bounds)) { types.name(function.tree.element(bounds, it), containers) }.joinToString("&", "$index§<", ">")
        }

    private fun parameters(function: Declaration, slot: Int, types: TypeMangler, containers: List<Declaration?>): String = buildList {
        function.tree.forEachChild(function.node, slot) { parameter ->
            val isVararg = function.tree[parameter, Slot.VARARG_ELEMENT_TYPE] != IrTree.NONE
            add(types.name(function.tree[parameter, Slot.TYPE], containers) + if (isVararg) "..." else "")
        }
    }.joinToString(";")

    private fun containers(declaration: Declaration): List<Declaration> =
        (listOf(declaration) + LocalContainers.of(declaration, resolver)).filter { it.kind != NodeKind.ANONYMOUS_INITIALIZER }

    companion object {
        private const val OWNER_POSITION = 1
        private const val STATIC_MARK = "#static"
        private val SIGNATURE_MARKS = Regex("""#static|\.{3}|\b\d+:\d+|\b\d+§|\b(?:in|out)\||[@?*]""")
        private val EMPTY_ELEMENTS = Regex("""(?<=[<({,;&])[,;&]+|[,;&]+(?=[>)}])""")
        private val PARAMETER = Regex("""\b(\d+):(\d+)(\??)""")

        fun parameterIndex(container: Declaration, symbol: Int): Int {
            if (container.kind != NodeKind.CLASS && container.kind != NodeKind.FUNCTION) return -1
            return container.typeParameters.indexOfFirst { container.tree[it, Slot.SYMBOL] == symbol }
        }
    }
}
