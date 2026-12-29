package gg.sona.sora.games.world

class ParticleSystem(world: World) : GameSystem {
    val particles = ArrayList<Particle>()

    init {
        world.events.on<GameEvent.Collided> { emit(world, it.place, 1, 0xC0C0C0) }
        world.events.on<GameEvent.Damaged> { emit(world, it.place, 1 + it.amount / 8, 0xFF6020) }
        world.events.on<GameEvent.Died> { emit(world, it.place, 24, it.team.color) }
    }

    override fun update(world: World) {
        particles.forEach { it.update() }
        particles.removeAll { !it.isAlive }
    }

    private fun emit(world: World, place: Vector, count: Int, color: Int) = repeat(count) {
        val direction = Vector(world.random.nextFloat() - 0.5f, world.random.nextFloat() - 0.5f)
        particles += Particle(place, direction * 8f, world.random.nextInt(20, 50), color)
    }
}
