package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class AssociatedObjects(private val program: ProgramLowering) {
    private val getters = LinkedHashMap<Pair<Declaration, Declaration>, Int>()
    private var finder: Int? = null

    fun finder(signature: Signature): Int = finder ?: program.declare(EXTERNAL, signature, FunctionFlag.MANAGED.mask).also { finder = it }

    fun discover(): Boolean {
        if (finder == null) return false
        val before = getters.size
        val described = program.classes.described
        for (type in described) for ((key, target) in associations(type)) {
            if (key in described && type to key !in getters) getters[type to key] = getter(type, key, target)
        }
        return getters.size > before
    }

    fun complete() {
        val builder = MirBuilder(program.module.functions[finder ?: return])
        builder.startBlock()
        for ((pair, getter) in getters) {
            val (type, key) = pair.toList().mapIndexed { index, declaration ->
                builder.compare(IntPredicate.EQ, builder.parameter(index), builder.globalAddress(program.classes.descriptor(declaration)))
            }
            val next = builder.nextBlock
            builder.branch(type, next, next + 2)
            builder.startBlock()
            builder.branch(key, next + 1, next + 2)
            builder.startBlock()
            builder.ret(builder.call(getter, MirType.REF))
            builder.startBlock()
        }
        builder.ret(builder.nullRef())
    }

    private fun associations(type: Declaration): List<Pair<Declaration, Declaration>> = buildList {
        if (type.isSynthetic) return@buildList
        type.tree.forEachChild(type.node, Slot.ANNOTATIONS) { node ->
            val argument = type.tree[node, Slot.ARGUMENTS].takeIf { it >= 0 && type.tree.kind(it) == NodeKind.CLASS_REFERENCE } ?: return@forEachChild
            val key = program.resolver.resolve(type.scope, SymbolReference(type.tree[node, Slot.SYMBOL])).owner ?: return@forEachChild
            val target = program.types.erased(type.scope, type.tree[argument, Slot.OPERAND_TYPE]).declaration ?: return@forEachChild
            if (Annotations.has(key, KEY)) add(key to target)
        }
    }

    private fun getter(type: Declaration, key: Declaration, target: Declaration): Int =
        program.lowered("associated:${type.name}:${key.name}", Signature(emptyList(), Representation.REFERENCE), type.scope) {
            initializers.instanceOf(target)
        }

    companion object {
        const val EXTERNAL = "Kotlin_TypeInfo_findAssociatedObject"
        private const val KEY = "kotlin.reflect/AssociatedObjectKey"
    }
}
