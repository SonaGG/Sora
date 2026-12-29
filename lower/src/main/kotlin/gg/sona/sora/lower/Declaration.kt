package gg.sona.sora.lower

import gg.sona.sora.klib.ClassFlags
import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.FieldFlags
import gg.sona.sora.klib.FunctionFlags
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Modality
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.PropertyFlags
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeParameterFlags

class Declaration internal constructor(
    internal val scope: Scope,
    val tree: IrTree,
    val node: Int,
    val parent: Declaration?,
    private val isLocalRoot: Boolean = false,
    private val syntheticName: String? = null,
) {
    val source: SourceFile get() = scope.source

    val kind: NodeKind get() = tree.kind(node)

    val symbol: SymbolReference get() = SymbolReference(this[Slot.SYMBOL])

    val isLocal: Boolean = isLocalRoot || parent?.isLocal == true

    val isSynthetic: Boolean get() = syntheticName != null

    val name: String by lazy(LazyThreadSafetyMode.NONE) {
        when {
            syntheticName == null -> source.name(symbol)
            parent == null -> syntheticName
            else -> "$syntheticName.invoke"
        }
    }

    val simpleName: String get() = if (this[Slot.NAME] == IrTree.NONE) UNNAMED else source.string(this[Slot.NAME])

    val uniqueName: String get() = if (isLocal) if (scope.identity == 0L) "$name#$node" else "$name#$node#${scope.identity.toString(Character.MAX_RADIX)}" else name

    internal val identity: Long by lazy(LazyThreadSafetyMode.NONE) { if (isLocal || isSynthetic) Identity.of(node, scope.identity) else source.identity(symbol) }

    val memberPath: String get() = name.removePrefix("${checkNotNull(owner).name}.")

    val function: FunctionFlags get() = FunctionFlags(this[Slot.FLAGS])

    val classFlags: ClassFlags get() = ClassFlags(this[Slot.FLAGS])

    val field: FieldFlags get() = FieldFlags(this[Slot.FLAGS])

    internal val isUncheckedLateinit: Boolean
        get() = parent?.kind == NodeKind.PROPERTY && !source.library.sharesVariables && PropertyFlags(parent[Slot.FLAGS]).isLateinit

    val dottedName: String get() = name.replace('/', '.').removePrefix(".")

    val owner: Declaration? get() = if (parent?.kind == NodeKind.PROPERTY || parent?.kind == NodeKind.ENUM_ENTRY) parent.parent else parent

    val isSuspend: Boolean get() = kind == NodeKind.FUNCTION && function.isSuspend

    val isAbstract: Boolean get() = function.modality == Modality.ABSTRACT

    val isVirtual: Boolean
        get() {
            val owner = owner ?: return false
            return this[Slot.DISPATCH_RECEIVER] != IrTree.NONE &&
                function.modality != Modality.FINAL && owner.classFlags.modality != Modality.FINAL
        }

    val parameters: List<Int> by lazy(LazyThreadSafetyMode.NONE) {
        buildList {
            if (this@Declaration[Slot.DISPATCH_RECEIVER] != IrTree.NONE) add(this@Declaration[Slot.DISPATCH_RECEIVER])
            tree.forEachChild(node, Slot.CONTEXT_PARAMETERS, ::add)
            if (this@Declaration[Slot.EXTENSION_RECEIVER] != IrTree.NONE) add(this@Declaration[Slot.EXTENSION_RECEIVER])
            tree.forEachChild(node, Slot.PARAMETERS, ::add)
        }
    }

    val regularParameterCount: Int
        get() {
            var count = 0
            tree.forEachChild(node, Slot.PARAMETERS) { count++ }
            return count
        }

    val typeParameters: List<Int> by lazy(LazyThreadSafetyMode.NONE) {
        if (kind in GENERIC) buildList { tree.forEachChild(node, Slot.TYPE_PARAMETERS, ::add) } else emptyList()
    }

    internal val isContainer: Boolean by lazy(LazyThreadSafetyMode.NONE) {
        typeParameters.isNotEmpty() || parent?.isContainer == true || CONTAINER_PACKAGES.any(name::startsWith)
    }

    val isReified: Boolean
        get() = kind == NodeKind.FUNCTION && typeParameters.any { TypeParameterFlags(tree[it, Slot.FLAGS]).isReified }

    val members: List<Declaration> by lazy(LazyThreadSafetyMode.NONE) {
        when (kind) {
            NodeKind.CLASS -> buildList { tree.forEachChild(node, Slot.DECLARATIONS) { add(child(it)) } }
            NodeKind.PROPERTY -> listOf(Slot.BACKING_FIELD, Slot.GETTER_FUNCTION, Slot.SETTER_FUNCTION)
                .map(::get).filter { it != IrTree.NONE }.map(::child)
            NodeKind.ENUM_ENTRY -> listOf(this[Slot.CORRESPONDING_CLASS]).filter { it != IrTree.NONE }.map(::child)
            else -> emptyList()
        }
    }

    val companion: Declaration? get() = members.firstOrNull { it.kind == NodeKind.CLASS && it.classFlags.kind == ClassKind.COMPANION_OBJECT }

    val fields: List<Declaration> by lazy(LazyThreadSafetyMode.NONE) {
        members.flatMap { if (it.kind == NodeKind.PROPERTY) it.members else listOf(it) }
            .filter { it.kind == NodeKind.FIELD && !it.field.isStatic }
    }

    internal val constant: ConstantValue? by lazy(LazyThreadSafetyMode.NONE) {
        val body = this[Slot.INITIALIZER]
        if (body == IrTree.NONE) return@lazy null
        val expression = IrTree(64)
        val value = source.file.expressionBody(body, this[Slot.START_OFFSET], IrDecoder(expression))
        ConstantValue.of(source, expression, value)
    }

    val functions: List<Declaration> by lazy(LazyThreadSafetyMode.NONE) {
        members.flatMap { if (it.kind == NodeKind.PROPERTY) it.members else listOf(it) }.filter { it.kind == NodeKind.FUNCTION }
    }

    operator fun get(slot: Int): Int = tree[node, slot]

    override fun toString(): String = name

    private fun child(node: Int) = Declaration(scope, tree, node, this, syntheticName = syntheticName)

    private companion object {
        const val UNNAMED = "<no name provided>"
        val CONTAINER_PACKAGES = listOf("kotlin.collections/", "kotlin.sequences/")
        val GENERIC = setOf(NodeKind.CLASS, NodeKind.FUNCTION, NodeKind.CONSTRUCTOR)
    }
}
