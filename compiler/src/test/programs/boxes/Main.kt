package boxes

fun same(left: Any?, right: Any?): Boolean = left === right

@Suppress("UNCHECKED_CAST")
fun <T> nothing(): T = null as T

fun logged(value: Int): Int {
    println("evaluated $value")
    return value
}

fun identities(one: Int) {
    println(same(true, one == 1))
    println(same(false, one == 2))
    println(same(127, 126 + one))
    println(same(-128, -129 + one))
    println(same(5L, 4L + one))
    println(same('b', 'a' + one))
    println(same(2.toByte(), (one + one).toByte()))
    println(same(2.toShort(), (one + one).toShort()))
    println(listOf(-128, -1, 0, 127, 128, -129, 100000).map { it * one })
    println(listOf('\u0000', 'z', '\u00FF', '\u0100').map { it.code })
    println(listOf(Byte.MIN_VALUE, Byte.MAX_VALUE).toString() + listOf(Long.MIN_VALUE, 127L, 128L))
}

fun equalities(holder: Holder?, count: Any?) {
    println(holder?.count == logged(1))
    println(logged(2) == holder?.count)
    println(count == logged(3))
    println(count != logged(4))
    println((holder?.count ?: 0) == 7)
}

fun nulls(flag: Boolean) {
    println((if (flag) nothing<Int>() else 0) == null)
    val value: Int? = if (flag) nothing<Int>() else 0
    println(value)
}

fun casts(value: Any?) {
    println((value as? Label)?.text)
    val label = value as? Label
    println(label == null || label.text.length == 5)
}

fun main() {
    identities(1)
    equalities(null, null)
    equalities(Holder(true, 0.0, 1), 3)
    equalities(Holder(true, 0.0, 7), 4L)
    nulls(true)
    nulls(false)
    casts(Label("label"))
    casts("other")
    casts(null)
    Holder(true, 1.5, null).exchange()
}
