package prebuilt

class Segment(val start: Vector, val end: Vector?, val width: Size) {
    companion object {
        val EMPTY = Segment(Vector(2f, 3f), null, Size(1.5f))
    }
}
