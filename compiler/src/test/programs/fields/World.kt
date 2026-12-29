package fields

class World(val shapes: Array<Shape>) {
    private val counter = Counter()
    val steps: Int get() = counter.steps

    fun total(rounds: Int): Int {
        var total = 0
        repeat(rounds) { round ->
            for (shape in shapes) {
                counter.step()
                total += shape.area() * (round + 1)
            }
        }
        return total
    }
}
