package arraymembers

fun total(vararg values: UInt): UInt {
    var sum = 0u
    for (value in values) sum += value
    return sum
}

fun main() {
    val tables = Tables(intArrayOf(1, 2), arrayOf("a", "b"), ubyteArrayOf(200u, 1u), null)
    println(tables)
    println(tables.copy(names = null))
    println(tables.hashCode() == tables.copy(numbers = intArrayOf(1, 2)).hashCode())
    println(tables.hashCode())
    val some = uintArrayOf(1u, 2u, 3u)
    println(total(*some))
    println(total(4u, *some, 5u, *some))
}
