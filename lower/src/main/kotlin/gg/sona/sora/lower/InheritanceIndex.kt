package gg.sona.sora.lower

internal class InheritanceIndex(private val resolver: Resolver) {
    private val classes = HashMap<Declaration?, MutableList<ClassInfo>>()
    private val selectors = HashMap<Declaration?, MutableList<Selector>>()

    fun add(type: ClassInfo) = ancestors(type).forEach { classes.getOrPut(it, ::ArrayList).add(type) }

    fun add(selector: Selector) {
        selectors.getOrPut(key(selector.declaration.owner), ::ArrayList).add(selector)
    }

    fun classesOf(selector: Selector): List<ClassInfo> = classesOf(selector.declaration.owner)

    fun classesOf(type: Declaration?): List<ClassInfo> = classes[key(type)]?.toList().orEmpty()

    fun selectorsOf(type: ClassInfo): List<Selector> = ancestors(type).flatMap { selectors[it].orEmpty() }.sortedBy(Selector::index)

    private fun ancestors(type: ClassInfo): Set<Declaration?> =
        type.supertypes.flatMapTo(linkedSetOf<Declaration?>(null)) { resolver.ancestors(it) }

    private fun key(type: Declaration?): Declaration? = type?.takeUnless { it.name == ANY }

    private companion object {
        const val ANY = "kotlin/Any"
    }
}
