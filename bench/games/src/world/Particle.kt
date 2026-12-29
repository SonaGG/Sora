package gg.sona.sora.games.world

class Particle(var position: Vector, var velocity: Vector, var life: Int, val color: Int) {
    val isAlive get() = life > 0

    fun update() {
        position += velocity * World.STEP
        velocity *= 0.94f
        life--
    }
}
