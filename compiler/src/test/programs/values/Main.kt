package values

fun total(items: List<Meters>): Meters = items.fold(Meters(0)) { left, right -> left + right }

fun maybe(flag: Boolean): Meters? = if (flag) Meters(9) else null

fun label(tag: Tag?): String = tag?.text ?: "none"

fun main() {
    println(Meters(3) + Meters(4))
    println(total(listOf(Meters(1), Meters(2))).amount)
    val any: Any = Meters(5)
    println(any)
    println(any is Meters)
    println((any as Meters).amount)
    println(any == Meters(5))
    println(Meters(5) == Meters(6))
    println(maybe(true)?.amount)
    println(maybe(false)?.amount)
    println(label(Tag("t")))
    println(label(null))
    println(Tag("q").hashCode() == Tag("q").hashCode())
    val measured: Measured = Meters(2)
    println(measured.describe())
    println(Meters(kilometers = 2, meters = 5))
    try {
        Meters(-1)
    } catch (failure: IllegalArgumentException) {
        println(failure.message)
    }
    val unsigned = 4000000000u
    println(unsigned)
    println(unsigned / 3u)
    println(unsigned > 5u)
    println((unsigned + 1000000000u).toInt())
    println(ULong.MAX_VALUE)
    println(uintArrayOf(1u, 2u, 3u).sum())
    val pairs = mapOf(Meters(1) to Tag("one"), Meters(2) to Tag("two"))
    println(pairs[Meters(2)]?.text)
    println(1.5 + 2)
    println(0.1f)
    println(1e100)
    println(3.0)
    println(Double.NaN)
    println(-1.0 / 0)
    println(100.0 / 3)
    convert(doubleArrayOf(0.0, -0.0, 1.9, -1.9, 3e9, -3e9, 1e19, -1e19, Double.NaN, Double.POSITIVE_INFINITY, Double.MIN_VALUE, 1.7e308))
}
