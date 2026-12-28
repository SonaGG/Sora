package retention

var kept: Item? = null

fun fill(count: Int): Int {
    var index = 0
    var last: Item? = null
    while (index < count) {
        last = Item(index, if (index % 16 == 0) null else last)
        index++
    }
    return last!!.id
}

fun total(first: Item?): Int {
    var sum = 0
    var item = first
    while (item != null) {
        sum += item.id
        item = item.next
    }
    return sum
}

fun main() {
    var round = 1
    while (round <= 5) {
        kept = Item(round, Item(round * 10, kept))
        Keeper.kept = Item(round * 100, Keeper.kept)
        println(fill(400000))
        println(total(kept))
        println(total(Keeper.kept))
        round++
    }
}
