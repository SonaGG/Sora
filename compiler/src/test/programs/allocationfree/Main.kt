package allocationfree

import gg.sona.sora.ForceInline
import gg.sona.sora.NoAllocation
import gg.sona.sora.runtime.YoungCollections

private val shapes = arrayOf(Circle(2), Square(3), Circle(4), Square(5))
private val numbers = IntArray(64) { it * 7 % 13 }
private val names = arrayOf("one", "two", "three")

@NoAllocation
private fun total(shapes: Array<Shape>): Int {
    var sum = 0
    for (shape in shapes) sum += shape.area()
    return sum
}

@NoAllocation
private fun moved(steps: Int): Int {
    var x = 0
    for (step in 0..<steps) {
        val point = Point(step, 1) + Point(x, step)
        x = point.x xor point.y
    }
    return x
}

@ForceInline
private fun apply(count: Int, action: (Int) -> Unit) {
    for (index in 0..<count) action(index)
}

@NoAllocation
private fun closures(values: IntArray): Int {
    val total = Total()
    apply(values.size) { total.value += values[it] }
    var sum = total.value
    values.forEachIndexed { index, value -> sum = sum xor index * value }
    return sum
}

@NoAllocation
private fun checked(index: Int): Int {
    require(index >= 0) { "The index $index is negative" }
    if (index >= names.size) throw IllegalStateException("There are only ${names.size} names, not $index")
    return names[index].length
}

@NoAllocation
private fun compared(text: String): Boolean = text == names[1] || text.hashCode() == 7

@NoAllocation
private fun sorted(values: IntArray): Int {
    for (end in values.size - 1 downTo 1) {
        for (index in 0..<end) {
            if (values[index] <= values[index + 1]) continue
            val next = values[index + 1]
            values[index + 1] = values[index]
            values[index] = next
        }
    }
    return values[0] * 100 + values[values.size - 1]
}

private inline fun measured(name: String, action: () -> Any) {
    val before = YoungCollections.allocatedBytes
    val result = action()
    val bytes = YoungCollections.allocatedBytes - before
    println("$name $result ${bytes < 64}")
}

fun main() {
    val all = Array<Shape>(shapes.size) { shapes[it] as Shape }
    measured("total") { total(all) }
    measured("moved") { moved(1000) }
    measured("closures") { closures(numbers) }
    measured("checked") { checked(2) }
    measured("compared") { compared("two") }
    measured("sorted") { sorted(numbers) }
    println(runCatching { checked(5) }.exceptionOrNull()?.message)
    println(runCatching { checked(-1) }.exceptionOrNull()?.message)
}
