package objects

object Registry {
    private var head: Item? = null
    var size = 0
        private set

    init {
        println("registry")
    }

    fun add(id: Int) {
        head = Item(id, head)
        size++
    }

    fun total(): Int {
        var sum = 0
        var item = head
        while (item != null) {
            sum += item.id
            item = item.next
        }
        return sum
    }
}
