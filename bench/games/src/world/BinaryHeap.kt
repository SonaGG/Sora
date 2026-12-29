package gg.sona.sora.games.world

class BinaryHeap<T>(private val comparator: Comparator<in T>) {
    private val items = ArrayList<T>()

    fun isNotEmpty() = items.isNotEmpty()

    fun push(item: T) {
        items.add(item)
        var index = items.lastIndex
        while (index > 0) {
            val parent = (index - 1) / 2
            if (comparator.compare(items[index], items[parent]) >= 0) return
            swap(index, parent)
            index = parent
        }
    }

    fun pop(): T {
        val top = items.first()
        val last = items.removeAt(items.lastIndex)
        if (items.isEmpty()) return top
        items[0] = last
        var index = 0
        while (true) {
            var smallest = index
            for (child in index * 2 + 1..index * 2 + 2) {
                if (child < items.size && comparator.compare(items[child], items[smallest]) < 0) smallest = child
            }
            if (smallest == index) return top
            swap(index, smallest)
            index = smallest
        }
    }

    private fun swap(first: Int, second: Int) {
        val item = items[first]
        items[first] = items[second]
        items[second] = item
    }
}
