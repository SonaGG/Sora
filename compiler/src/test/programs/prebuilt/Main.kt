package prebuilt

private val first = Counter(1, null)
private val second = Counter(1, null)
private var replaced = Vector(3f, 4f)
private val listed = listOf(Vector.ZERO, Vector.UNIT)

private fun allocate(): Int = List(1_000) { Vector(it.toFloat(), 0f) }.count { it == Vector.ZERO }

fun main() {
    println("${Vector.ZERO} ${Vector.UNIT} ${Vector.ZERO == Vector.ORIGIN} ${Vector.ZERO === Vector.ORIGIN} ${Vector.ZERO === Vector.ZERO}")
    first.count += 10
    println("${first.count} ${second.count} ${first.label} ${first.doubled} ${first === second}")
    replaced = Vector(replaced.y, replaced.x)
    println("$replaced ${listed[0] === Vector.ZERO} ${allocate()}")
    println("${Segment.EMPTY.start} ${Segment.EMPTY.end} ${Segment.EMPTY.width.pixels}")
    println("before")
    println(Traced(2).number + Traced.FIRST.number)
    println(Loud(3).number + Loud.QUIET.number)
    println("${Left.OTHER.number} ${Left.OWN.number} ${Right.OTHER.number} ${Right.OWN.number}")
    Settings.current = Vector(1f, Settings.current.x)
    Settings.counter.count++
    println("${Settings.current} ${Settings.counter.count} ${Settings.counter.label} ${Settings.limit} ${Settings.anything}")
    val text = Vector.UNIT.hashCode() == Vector(1f, -1f).hashCode()
    println("$text ${allocate()} ${Settings.current}")
}
