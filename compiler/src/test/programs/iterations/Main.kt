package iterations

const val LARGEST: UShort = 999u

fun fail(): Unit = throw IllegalStateException("failed")

fun recover(): String {
    var result = ""
    try {
        fail()
    } catch (error: IllegalStateException) {
        listOf(1, 2, 3, 4, 5).forEach {
            if (it == 3) return@forEach
        }
        result += "O"
    } finally {
        result += "K"
    }
    return result
}

fun descend(): List<Int> {
    val values = mutableListOf<Int>()
    for (value in LARGEST downTo UShort.MIN_VALUE) values.add(value.toInt())
    return values
}

fun main() {
    println(recover())
    val ascending = mutableListOf<Int>()
    for (value in 0..LARGEST.toInt()) ascending.add(value)
    val expected = (LARGEST.toInt() downTo 0).toList()
    println(ascending == expected.reversed())
    val values = descend()
    println("${values.size} ${values == expected}")
}
