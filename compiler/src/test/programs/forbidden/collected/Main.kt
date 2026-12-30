package forbidden.collected

import gg.sona.sora.Arc
import gg.sona.sora.NeverInline

private var last: Any? = null
private var later: (() -> Int)? = null
private val names = ArrayList<String>()

@NeverInline
private fun keep(value: Any?) {
    last = value
}

private fun objects(count: Int) = keep(Item(count, "item"))

private fun arrays(count: Int) = keep(FloatArray(count))

private fun lists(count: Int) {
    names.add(if (count == 0) "none" else "some")
}

private fun texts(count: Int) = println("count: $count")

private fun lambdas(count: Int) {
    later = { count + 1 }
}

private fun boxes(count: Int) = keep(count)

private fun weaks(count: Int) {
    val door = Arc(Door(count))
    val weak = door.downgrade()
    weak.upgrade()?.close()
    door.close()
}

private fun failures(count: Int) = require(count >= 0) { "The count $count is negative" }

fun main(arguments: Array<String>) {
    val count = arguments.size
    objects(count)
    arrays(count)
    lists(count)
    texts(count)
    lambdas(count)
    boxes(count)
    weaks(count)
    failures(count)
}
