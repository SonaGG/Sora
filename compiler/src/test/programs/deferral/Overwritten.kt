package deferral

private var state = 1
private val marker = Point(1, 2)

fun write(value: Int) {
    state = value
}

fun read(): String = "$state ${marker.x}"
