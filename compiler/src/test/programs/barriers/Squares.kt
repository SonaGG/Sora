package barriers

class Squares : AbstractMap<Int, Int>() {
    override val entries: Set<Map.Entry<Int, Int>> get() = emptySet()

    override fun containsKey(key: Int) = true

    override fun get(key: Int): Int? = key * key
}
