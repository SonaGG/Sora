package gg.sona.sora.games.world

class MovementSystem : GameSystem {
    override fun update(world: World) = world.motions.forEach { entity, motion ->
        val transform = world.transforms.require(entity)
        val drag = world.map.tileAt(transform.position).drag
        motion.velocity = (motion.velocity + (motion.desired - motion.velocity) * RESPONSE).limited(motion.maximumSpeed)
        val step = motion.velocity * (World.STEP * drag)
        transform.position = move(world, transform.position, step, motion)
        if (motion.velocity.length > 0.01f) transform.facing = motion.velocity.normalized()
    }

    private fun move(world: World, position: Vector, step: Vector, motion: Motion): Vector {
        val target = world.clamp(position + step)
        if (world.map.tileAt(target).isWalkable) return target
        val horizontal = world.clamp(Vector(target.x, position.y))
        val vertical = world.clamp(Vector(position.x, target.y))
        return listOf(horizontal, vertical).firstOrNull { world.map.tileAt(it).isWalkable }
            ?: position.also { motion.velocity = Vector.ZERO }
    }

    private companion object {
        const val RESPONSE = 0.2f
    }
}
