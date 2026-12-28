package recursion

tailrec fun count(from: Int, step: Int = 1 + from % 2, trail: () -> Int = { from + step }): Int =
    if (from > 1_000_000) trail() else count(from + step)

tailrec fun sum(limit: Int, total: Long = 0): Long =
    if (limit == 0) total else sum(limit - 1, total + limit)

tailrec fun drain(remaining: Int) {
    if (remaining > 500_000) {
        drain(remaining - 1)
    } else if (remaining > 0) {
        drain(remaining - 1)
        return
    }
}

fun main() {
    println(isInterruptible())
    println(count(0))
    println(sum(1_000_000))
    drain(1_000_000)
    println(Walker.walk(1_000_000))
    val outer = Shelf("top")
    println(outer.Book().title + outer.Book("own").title + outer.Book(3).title)
}
