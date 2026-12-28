package arrays

fun sum(vararg values: Int): Int {
    var total = 0
    for (value in values) total += value
    return total
}

fun fill(size: Int): Array<String> = Array(size) { "item $it" }

fun main() {
    val numbers = intArrayOf(5, 3, 9, 1)
    println(sum() + sum(1) + sum(1, *numbers, 2, *numbers))
    println(numbers.joinToString())
    println(numbers.sorted())
    println(fill(3).toList())
    println(LongArray(3) { it * 10000000000L }.contentToString())
    println(DoubleArray(2) { it + 0.5 }.contentToString())
    println(BooleanArray(2) { it == 1 }.contentToString())
    println(CharArray(3) { 'a' + it }.concatToString())
    println(byteArrayOf(1, -2, 127).contentToString())
    val grid = Array(3) { row -> IntArray(3) { row * it } }
    var trace = 0
    for (index in grid.indices) trace += grid[index][index]
    println(trace)
    for (index in 4 downTo 1) print("$index ")
    println()
    for (letter in 'x'..'z') print(letter)
    println()
    for (value in 0L until 3L) print(value)
    println()
    for (value in Int.MAX_VALUE - 1..Int.MAX_VALUE) println(value)
    for (value in 5..4) println("never $value")
    for (value in 0..10 step 4) print("$value ")
    println()
    outer@ for (row in 0..<3) {
        for (column in 0..<3) {
            if (column == 2) continue@outer
            if (row == 2) break@outer
            print("$row$column ")
        }
    }
    println()
    val copy = numbers.copyOf(6)
    copy[5] = 4
    println(copy.contentToString())
    println(numbers.contentEquals(intArrayOf(5, 3, 9, 1)))
    try {
        println(numbers[4])
    } catch (failure: IndexOutOfBoundsException) {
        println("outside")
    }
    try {
        println(IntArray(-1).size)
    } catch (failure: IllegalArgumentException) {
        println("negative")
    }
    println(arrayOf<Any?>(1, "two", null, 3.0).size)
    val words = ArrayList<String>()
    for (index in 0..<1000) words.add("w$index")
    println(words.filter { it.endsWith("99") })
    println(words.size)
}
