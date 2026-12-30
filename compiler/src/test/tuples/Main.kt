package tuples

val origin = Vector(0f, 0f, 0f)
var current = Labelled("global", Vector(1f, 2f, 3f), listOf("a", "b"))
private val computed = Vector(origin.x + 2f, Vector.UP.y, 5f)

fun split(value: Int): Fraction = if (value % 2 == 0) Fraction(value / 2, 1) else Fraction(value, 2)

fun choose(kind: Int): Labelled = when (kind) {
    0 -> Labelled("zero", Vector.UP, emptyList())
    1 -> Labelled("one", Vector(1f), List(3) { "t$it" })
    else -> throw IllegalStateException("kind $kind")
}

fun attempt(kind: Int): String {
    var last = Labelled("none", origin, emptyList())
    return try {
        last = choose(kind)
        last = Labelled(last.text + "!", last.position * 2f, last.tags + "more")
        choose(kind + 1).text + last.describe()
    } catch (failure: IllegalStateException) {
        "${failure.message} after ${last.describe()}"
    } finally {
        current = last
    }
}

fun shifted(at: Vector = Vector(1f, 1f, 1f), by: Float = at.x, times: Int = 2): Vector {
    var result = at
    repeat(times) { result += Vector(by) }
    return result
}

tailrec fun walk(at: Vector, step: Vector, left: Int): Vector = if (left == 0) at else walk(at + step, step * 0.5f, left - 1)

inline fun <T> twice(value: T, change: (T) -> T): T = change(change(value))

fun <T> kept(value: T, holder: Holder<T>): T = holder.value.also { holder.value = value }

fun fields() {
    val body = Body(Vector(1f, 2f, 3f), null, choose(1), Vector(9f))
    repeat(4) { body.position += Vector(1f, 0f, 0.5f) }
    body.shared = body.position * 2f
    body.label = Labelled("changed", body.position, listOf("x"))
    body.grow(Bounds(-3, -2, 0, 9))
    println("${body.position} ${body.start} ${body.label} ${body.shared} ${body.area}")
    println(Body(origin, origin, current, origin).start)
    val property = Body::position
    property.set(body, Vector.UP)
    println(property.get(body) == Vector.UP)
    println(body::area.get())
}

fun closures() {
    val captured = choose(1)
    var sum = Vector(0f)
    val add = { by: Vector -> sum += by; sum }
    println((0..<3).map { add(captured.position * it.toFloat()) })
    println(sum)
    val operation: (Vector, Float) -> Vector = Vector::times
    println(operation(captured.position, 4f))
    val bound = captured.position::plus
    println(bound(Vector.UP))
    println(bound == captured.position::plus)
    println(twice(Fraction(1, 2)) { Fraction(it.above + 1, it.below * 3) })
    val make = ::Fraction
    println(make(7, 8))
}

fun virtuals() {
    val all = listOf(choose(0), Fixed(Vector(4f)), choose(1), Fixed(origin))
    for (each in all) println("${each.describe()} ${each.moved(Vector(1f))}")
    println(listOf(Fraction(1, 2), Fraction(1, 3), Fraction(3, 4)).sorted())
    println(maxOf(Fraction(5, 7), Fraction(6, 7)))
}

fun equality() {
    val value = Labelled("e", Vector(1f, Float.NaN, -0f), listOf("q"))
    println(value == Labelled("e", Vector(1f, Float.NaN, -0f), listOf("q")))
    println(value == Labelled("e", Vector(1f, Float.NaN, 0f), listOf("q")))
    println(value.hashCode() == Labelled("e", Vector(1f, Float.NaN, -0f), listOf("q")).hashCode())
    val any: Any = Fraction(2, 4)
    println(any == Fraction(2, 4))
    println(any == Fraction(1, 2))
    println(any is Fraction)
    println((any as? Vector)?.x)
    println(setOf(Fraction(1, 2), Fraction(1, 2), Fraction(2, 4)))
    println(Place(Vector.UP) == Place(Vector(0f, 1f, 0f)))
    println(Place(Vector.UP))
}

fun shapes() {
    println(Mixed(true, -3, 'q', -300, 1L shl 40, 0.25, 1.5f, -7))
    println(listOf(Mixed(false, 127, '\u4e2d', 32000, -1, -2.5, 3f, 8)).first().short)
    println(Wide(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 13, 14, 15, 16, 17))
    println(Matrix(1f, 2f, 3f, 4f, 5f, 6f, 7f, 8f, 9f, 10f, 11f, 12f, 13f, 14f, 15f, 16f).transposed().transposed().transposed())
    println(Longs(1, 2, 3, 4))
    println(Names("a", "b", "c", 4))
    val holder = Holder(Vector(1f))
    println(kept(Vector(2f), holder))
    println(holder.value)
    try {
        println(Bounds(3, 0, 1, 0))
    } catch (failure: IllegalArgumentException) {
        println(failure.message)
    }
}

fun coroutines() {
    println(
        Machine.run {
            var total = Vector(1f, 2f, 3f)
            val name = "kept"
            val label = Labelled(name, total, listOf(name))
            repeat(3) { total += Machine.next() }
            println(label)
            total + label.position
        },
    )
}

fun survive() {
    var last = choose(1)
    val history = ArrayList<Labelled>()
    for (index in 0..<200) {
        last = Labelled("n$index", last.position + Vector(1f), listOf("t$index", last.text))
        if (index % 50 == 0) history.add(last)
    }
    println(last)
    println(history)
}

fun main() {
    println(computed)
    println(current)
    println((0..<4).map(::split))
    println(attempt(0))
    println(attempt(1))
    println(attempt(2))
    println(current)
    println(shifted())
    println(shifted(times = 1))
    println(shifted(Vector.UP, 2f))
    println(walk(origin, Vector(8f), 5))
    fields()
    closures()
    virtuals()
    equality()
    shapes()
    coroutines()
    survive()
    flatArrays()
    buffers()
    flatLists()
    flatSurvivors()
}
