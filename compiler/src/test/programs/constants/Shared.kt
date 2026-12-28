package constants

inline fun shared(block: () -> String = {
    var result = "O"
    var count = 0
    val append = {
        result += "K"
        count++
    }
    append()
    append()
    "$result $count"
}): String = block()

fun plain(block: () -> Int = {
    var total: Int
    val assign = { total = 4 }
    assign()
    total = 3
    listOf(1, 2).forEach { total += it }
    val add = { total += 10 }
    add()
    total
}): Int = block()
