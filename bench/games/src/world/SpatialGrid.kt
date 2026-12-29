package gg.sona.sora.games.world

class SpatialGrid(size: Int, private val cellSize: Int) : GameSystem {
    private val columns = (size + cellSize - 1) / cellSize
    private val cells = List(columns * columns) { mutableListOf<Neighbor>() }

    override fun update(world: World) {
        cells.forEach { it.clear() }
        world.transforms.forEach { entity, transform ->
            val body = world.bodies.require(entity)
            val position = transform.position
            cellAt(position).add(Neighbor(entity, position, body.radius, body.mass, world.teams.require(entity)))
        }
    }

    inline fun forEachNear(position: Vector, radius: Float, action: (Neighbor) -> Unit) {
        for (row in rangeOf(position.y, radius)) {
            for (column in rangeOf(position.x, radius)) cell(column, row).forEach(action)
        }
    }

    fun near(position: Vector, radius: Float): Sequence<Neighbor> = rangeOf(position.y, radius).asSequence()
        .flatMap { row -> rangeOf(position.x, radius).asSequence().flatMap { column -> cell(column, row) } }
        .filter { it.position.distanceTo(position) <= radius }

    fun rangeOf(center: Float, radius: Float) = index(center - radius)..index(center + radius)

    fun cell(column: Int, row: Int): List<Neighbor> = cells[row * columns + column]

    private fun cellAt(position: Vector) = cells[index(position.y) * columns + index(position.x)]

    private fun index(coordinate: Float) = (coordinate.toInt() / cellSize).coerceIn(0, columns - 1)
}
