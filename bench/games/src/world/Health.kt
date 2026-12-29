package gg.sona.sora.games.world

class Health(var current: Int, val maximum: Int) {
    val isAlive get() = current > 0
}
