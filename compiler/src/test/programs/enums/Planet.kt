package enums

enum class Planet(val mass: Int) {
    EARTH(6) {
        override fun moons(): Int = 1
    },
    MARS(1) {
        override fun moons(): Int = 2
    },
    PLUTO(0),
    ;

    open fun moons(): Int = mass

    companion object {
        val heaviest: Planet = entries.maxBy { it.mass }
    }
}
