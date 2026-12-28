package gg.sona.sora.games.world

data class Weapon(val name: String, val range: Float, val damage: IntRange, val cooldown: Int, var readyAt: Int = 0)
