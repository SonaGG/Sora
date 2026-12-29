package frames

fun main() = println(descend(60).size)

fun descend(depth: Int): List<Int> {
    if (depth == 0) return emptyList()
    val first = listOf(depth + 0)
    val second = listOf(depth + 1)
    val third = listOf(depth + 2)
    val fourth = listOf(depth + 3)
    val fifth = listOf(depth + 4)
    val sixth = listOf(depth + 5)
    val seventh = listOf(depth + 6)
    val eighth = listOf(depth + 7)
    val ninth = listOf(depth + 8)
    val tenth = listOf(depth + 9)
    val eleventh = listOf(depth + 10)
    val twelfth = listOf(depth + 11)
    var visited = 0
    eightTimes { eightTimes { eightTimes { visited = Step(visited + 1).number } } }
    val rest = descend(depth - 1)
    return rest + first + second + third + fourth + fifth + sixth +
        seventh + eighth + ninth + tenth + eleventh + twelfth + visited
}

inline fun eightTimes(action: () -> Unit) {
    action()
    action()
    action()
    action()
    action()
    action()
    action()
    action()
}
