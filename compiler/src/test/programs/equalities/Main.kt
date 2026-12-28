package equalities

fun badge(isMissing: Boolean): Badge? = if (isMissing) null else Badge(Name(null))

fun areEqual(first: Any?, second: Any?) = first == second

fun main() {
    println(Angle(10) == Angle(370))
    println(Angle(10) == Angle(20))
    val missing: Angle? = null
    println(missing == Angle(0))
    println(Name("a") == Name("a"))
    println(badge(true) == badge(false))
    println(areEqual(badge(true), badge(false)))
    println(badge(false))
}
