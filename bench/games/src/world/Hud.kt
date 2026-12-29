package gg.sona.sora.games.world

import kotlin.math.roundToInt

class Hud(private val world: World, private val scoreboard: Scoreboard, private val particles: ParticleSystem) {
    fun lines(): List<String> = buildList {
        add("Time ${time()}  Entities ${grouped(world.population)}  Particles ${grouped(particles.particles.size)}")
        add("Events ${grouped(world.events.dispatched.toInt())}  Leaders ${scoreboard.leaders()}")
        addAll(scoreboard.standings())
        addAll(scoreboard.recentMessages().map { "> $it" })
        SPOTLIGHT.mapNotNullTo(this) { describe(it) }
    }

    private fun describe(entity: Int): String? {
        val health = world.healths[entity] ?: return null
        val position = world.transforms.require(entity).position
        val share = health.current * 10 / health.maximum
        val bar = "#".repeat(share) + ".".repeat(10 - share)
        return "${world.weapons.require(entity).name.lowercase()} $entity [$bar] at ${decimal(position.x)}, ${decimal(position.y)}"
    }

    private fun time(): String {
        val seconds = world.tick / 60
        return listOf(seconds / 60, seconds % 60, world.tick % 60).joinToString(":") { it.toString().padStart(2, '0') }
    }

    private fun decimal(value: Float): String {
        val scaled = (value * 100).roundToInt()
        return "${scaled / 100}.${(scaled % 100).toString().padStart(2, '0')}"
    }

    private fun grouped(value: Int) = value.toString().reversed().chunked(3).joinToString(",").reversed()

    private companion object {
        val SPOTLIGHT = 0 until 400 step 25
    }
}
