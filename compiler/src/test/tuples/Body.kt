package tuples

import kotlin.concurrent.Volatile

class Body(var position: Vector, val start: Vector?, var label: Labelled, @Volatile var shared: Vector) {
    var area = Bounds(0, 0, 1, 1)
        private set

    fun grow(other: Bounds) {
        area = area.union(other)
    }
}
