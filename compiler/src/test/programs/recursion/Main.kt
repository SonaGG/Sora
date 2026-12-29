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

tailrec fun turn(direction: Direction, steps: Int): Direction = when (direction) {
    Direction.STILL -> direction
    Direction.LEFT -> turn(if (steps > 0) Direction.RIGHT else Direction.STILL, steps - 1)
    Direction.RIGHT -> turn(Direction.LEFT, steps - 1)
}

tailrec fun isReached(from: Int, limit: Int): Boolean =
    if (from >= 1_000_000) from == limit else isReached(from + 1, limit)

tailrec fun isPassed(from: Int, limit: Int): Boolean =
    if (from >= 1_000_000) from > limit else isPassed(from + 1, limit)

fun main() {
    println(isInterruptible())
    println(count(0))
    println(sum(1_000_000))
    drain(1_000_000)
    println(Walker.walk(1_000_000))
    println("${turn(Direction.LEFT, 1_000_000)} ${isReached(0, 1_000_000)} ${isPassed(0, 1_000_000)}")
    val outer = Shelf("top")
    println(outer.Book().title + outer.Book("own").title + outer.Book(3).title)
}
