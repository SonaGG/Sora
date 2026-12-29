package gg.sona.sora.games.world

sealed interface Behavior {
    data object Idle : Behavior

    data class Wander(val goal: Vector) : Behavior

    data class Chase(val target: Int, val givesUpAt: Int) : Behavior

    data class Follow(val path: List<GridPoint>, val index: Int) : Behavior
}
