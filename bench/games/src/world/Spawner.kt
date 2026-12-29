package gg.sona.sora.games.world

class Spawner(private val world: World) {
    private val respawns = ArrayDeque<Pair<Int, Int>>()

    init {
        world.events.on<GameEvent.Died> {
            world.remove(it.entity)
            respawns.addLast(world.tick + 30 to it.entity)
        }
    }

    fun update() {
        while (respawns.isNotEmpty() && respawns.first().first <= world.tick) spawn(respawns.removeFirst().second)
    }

    fun spawn(entity: Int) = with(world) {
        val isLarge = random.nextInt(10) == 0
        transforms[entity] = Transform(map.randomFloor(random).center, Vector(1f, 0f))
        motions[entity] = Motion(Vector.ZERO, Vector.ZERO, 3f + random.nextFloat() * 3f)
        bodies[entity] = if (isLarge) Body(World.LARGEST_RADIUS, 4f) else Body(0.25f, 1f)
        healths[entity] = (if (isLarge) 300 else 100).let { Health(it, it) }
        teams[entity] = Team.entries.random(random)
        weapons[entity] = ARMORY.random(random).copy(readyAt = tick + random.nextInt(30))
        minds[entity] = Mind(Behavior.Idle, tick + random.nextInt(30))
    }

    private companion object {
        val ARMORY = listOf(
            Weapon("Sword", 0.9f, 8..16, 24),
            Weapon("Spear", 1.6f, 6..12, 30),
            Weapon("Bow", 3f, 3..9, 45),
        )
    }
}
