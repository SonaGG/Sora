package enums

enum class Direction {
    NORTH,
    EAST,
    SOUTH,
    WEST,
    ;

    fun opposite(): Direction = entries[(ordinal + 2) % entries.size]
}
