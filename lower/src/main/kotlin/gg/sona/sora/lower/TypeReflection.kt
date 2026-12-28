package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.klib.TypeParameterFlags
import gg.sona.sora.klib.TypeProjection
import gg.sona.sora.klib.Variance

internal class TypeReflection(private val program: ProgramLowering) {
    private val objects = HashMap<List<Any?>, Int>()
    private val mangler = Mangler(program.resolver)
    private val open = HashSet<Pair<Declaration, Int>>()
    private val type by lazy { program.resolver.classNamed("kotlin.reflect", "KTypeImpl") }
    private val projections by lazy { program.resolver.classNamed("kotlin.native.internal", "KTypeProjectionList") }
    private val parameter by lazy { program.resolver.classNamed("kotlin.native.internal", "KTypeParameterImpl") }

    fun of(scope: Scope, type: Int, container: Declaration?): Int = of(scope, type, container, isNullable = false)

    private fun of(scope: Scope, type: Int, container: Declaration?, isNullable: Boolean): Int {
        val tree = IrTree(64)
        val node = scope.source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) == NodeKind.DEFINITELY_NOT_NULL_TYPE) {
            return of(scope, tree.element(tree[node, Slot.INTERSECTED_TYPES], 0), container, isNullable)
        }
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) return create(null, emptyList(), isNullable = false)
        val symbol = SymbolReference(tree[node, Slot.SYMBOL])
        val isMarked = isNullable || tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        if (symbol.kind != SymbolKind.CLASS) {
            val argument = scope.typeArgument(symbol)?.takeIf(TypeArgument::isReified) ?: return create(parameter(symbol, container), emptyList(), isMarked)
            return of(argument.scope, argument.type, argument.container, isMarked)
        }
        val block = tree[node, Slot.TYPE_PROJECTIONS]
        val arguments = List(tree.count(block)) { index ->
            val projection = TypeProjection(tree.element(block, index))
            if (projection.isStar) STAR to null else id(projection.variance) to of(scope, projection.type, container)
        }
        return create(program.classes.reference(program.resolver.resolve(scope, symbol)), arguments, isMarked)
    }

    private fun create(classifier: Int?, arguments: List<Pair<Int, Int?>>, isNullable: Boolean): Int = instance(
        type,
        "classifier" to classifier,
        "arguments" to instance(projections, "variance" to numbers(arguments.map { it.first }), "type" to references(arguments.map { it.second })),
        "isMarkedNullable" to if (isNullable) 1 else 0,
    )

    private fun parameter(symbol: SymbolReference, container: Declaration?): Int {
        val owners = if (container == null) emptyList() else listOf(container) + LocalContainers.of(container, program.resolver)
        val owner = owners.firstOrNull { Mangler.parameterIndex(it, symbol.code) >= 0 }
            ?: throw UnsupportedFeatureException("Type of a type parameter outside its declaration")
        val node = owner.typeParameters[Mangler.parameterIndex(owner, symbol.code)]
        if (!open.add(owner to node)) throw UnsupportedFeatureException("Type of a type parameter with recursive bounds")
        val block = owner.tree[node, Slot.SUPER_TYPES]
        val bounds = List(owner.tree.count(block)) { of(owner.scope, owner.tree.element(block, it), owner) }
        open.remove(owner to node)
        val flags = TypeParameterFlags(owner.tree[node, Slot.FLAGS])
        val name = if (owner.kind == NodeKind.CLASS) owner.dottedName else "${owner.dottedName}.${mangler.signature(owner)}"
        return instance(
            parameter,
            "name" to program.string(owner.source.string(owner.tree[node, Slot.NAME])),
            "containerFqName" to program.string(name),
            "upperBoundsArray" to references(bounds),
            "varianceId" to id(flags.variance),
            "isReified" to if (flags.isReified) 1 else 0,
        )
    }

    private fun instance(owner: Declaration, vararg values: Pair<String, Int?>): Int = objects.getOrPut(listOf(owner, *values)) {
        val shape = program.shapes.of(owner)
        val slots = shape.all.associateBy { it.declaration?.parent?.simpleName }
        val stored = values.mapNotNull { (name, value) -> value?.let { slots.getValue(name) to StaticValue(it.toLong()) } }
        program.statics.instance("type:${objects.size}", program.classes.of(owner).typeInfo, shape, stored.toMap())
    }

    private fun references(elements: List<Int?>): Int =
        if (elements.isEmpty()) program.arrays.empty(ArrayType.Array)
        else objects.getOrPut(listOf(ArrayType.Array, elements)) { program.statics.array("type:${objects.size}", elements) }

    private fun numbers(elements: List<Int>): Int =
        if (elements.isEmpty()) program.arrays.empty(ArrayType.IntArray)
        else objects.getOrPut(listOf(ArrayType.IntArray, elements)) { program.statics.numbers("type:${objects.size}", elements) }

    private fun id(variance: Variance): Int = when (variance) {
        Variance.INVARIANT -> 0
        Variance.IN -> 1
        Variance.OUT -> 2
    }

    private companion object {
        const val STAR = -1
    }
}
