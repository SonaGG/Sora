package barriers

class Lengths : Set<String> {
    override val size get() = 1

    override fun contains(element: String) = element.length == 3

    override fun containsAll(elements: Collection<String>) = elements.all(::contains)

    override fun isEmpty() = false

    override fun iterator() = listOf("abc").iterator()
}
