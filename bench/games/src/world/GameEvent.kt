package gg.sona.sora.games.world

sealed class GameEvent {
    data class Collided(val first: Int, val second: Int, val impulse: Float, val place: Vector) : GameEvent()

    data class Damaged(val attacker: Int, val target: Int, val amount: Int, val place: Vector) : GameEvent()

    data class Died(val entity: Int, val team: Team, val killer: Int, val place: Vector) : GameEvent()

    data class Arrived(val entity: Int, val steps: Int) : GameEvent()
}
