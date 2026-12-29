package evaluated

object Dependent {
    val seen = Registry.total
    val size = Registry.names.size
    val first = Tables.squares[3]
    val fixed = Point.LINKED.y + Tile.SWAMP.cost
}
