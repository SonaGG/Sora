package enums

fun name(planet: Planet): String = when (planet) {
    Planet.EARTH -> "home"
    Planet.MARS -> "red"
    else -> "far"
}

fun main() {
    println(Planet.entries)
    println(Planet.valueOf("MARS").mass)
    println(Planet.values().size)
    for (planet in Planet.entries) println("${planet.ordinal} ${planet.name} ${name(planet)} ${planet.moons()}")
    println(Direction.NORTH.opposite())
    println(Direction.NORTH < Direction.SOUTH)
    println(Direction.EAST.compareTo(Direction.NORTH))
    try {
        Direction.valueOf("UP")
    } catch (failure: IllegalArgumentException) {
        println(failure.message)
    }
    println(Planet.EARTH == Planet.MARS)
    val counts = HashMap<Direction, Int>()
    for (index in 0..9) counts[Direction.entries[index % 3]] = index
    println(counts[Direction.NORTH])
    println(Planet.heaviest)
    println(Signal.Tower.locate())
    println(Signal.count())
}
