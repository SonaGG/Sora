package gg.sona.sora.games.world

import gg.sona.sora.games.common.Checksum
import kotlin.random.Random

class World(val population: Int, seed: Int = 42) {
    val random = Random(seed)
    val map = TileMap(SIZE, random)
    val transforms = ComponentStore<Transform>()
    val motions = ComponentStore<Motion>()
    val bodies = ComponentStore<Body>()
    val healths = ComponentStore<Health>()
    val teams = ComponentStore<Team>()
    val weapons = ComponentStore<Weapon>()
    val minds = ComponentStore<Mind>()
    val events = EventBus()
    val grid = SpatialGrid(SIZE, 2)
    val particles = ParticleSystem(this)
    private val hud = Hud(this, Scoreboard(this), particles)
    private val spawner = Spawner(this)
    private val systems = listOf(grid, DecisionSystem(Pathfinder(map)), MovementSystem(), CollisionSystem(), CombatSystem(), particles)

    var tick = 0
        private set

    init {
        repeat(population, spawner::spawn)
    }

    fun step(): List<String> {
        tick++
        systems.forEach { it.update(this) }
        events.dispatch()
        spawner.update()
        return hud.lines()
    }

    fun remove(entity: Int) = listOf(transforms, motions, bodies, healths, weapons, minds).forEach { it.remove(entity) }

    fun clamp(position: Vector) = Vector(position.x.coerceIn(0.01f, SIZE - 0.01f), position.y.coerceIn(0.01f, SIZE - 0.01f))

    fun addTo(checksum: Checksum) {
        transforms.forEach { entity, transform ->
            checksum.add(entity)
            checksum.add(transform.position.x)
            checksum.add(transform.position.y)
            checksum.add(healths.require(entity).current)
        }
        checksum.add(particles.particles.size)
        checksum.add(events.dispatched)
    }

    companion object {
        const val SIZE = 256
        const val STEP = 1f / 60f
        const val LARGEST_RADIUS = 0.45f
    }
}
