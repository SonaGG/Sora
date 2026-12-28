package gg.sona.sora.lower

internal class InstanceTable(private val resolver: Resolver, instantiated: Collection<ClassInfo>) {
    private val instances = HashMap<Declaration, MutableList<Int>>()

    init {
        for (type in instantiated) {
            for (ancestor in type.supertypes.flatMapTo(HashSet(), resolver::ancestors)) instances.getOrPut(ancestor, ::ArrayList).add(type.id)
        }
    }

    fun of(type: ClassInfo): List<IntRange> = if (type.closure == null) of(type.supertypes.single()) else listOf(type.id..type.id)

    fun of(type: Declaration): List<IntRange> = IdRanges.of(instances[type].orEmpty().sorted())
}
