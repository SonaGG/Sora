package containers

class Bag : AbstractMutableList<Item>() {
    private val items = ArrayList<Item>()

    override val size: Int get() = items.size

    override fun get(index: Int): Item = items[index]

    override fun set(index: Int, element: Item): Item = items.set(index, element)

    override fun add(index: Int, element: Item) = items.add(index, element)

    override fun removeAt(index: Int): Item = items.removeAt(index)
}
