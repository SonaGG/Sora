package gg.sona.sora.games.world

class CollisionSystem : GameSystem {
    override fun update(world: World) = world.transforms.forEach { entity, transform ->
        val body = world.bodies.require(entity)
        world.grid.forEachNear(transform.position, body.radius + World.LARGEST_RADIUS) { other ->
            if (other.entity > entity) separate(world, entity, transform, body, other)
        }
    }

    private fun separate(world: World, entity: Int, transform: Transform, body: Body, other: Neighbor) {
        val offset = transform.position - other.position
        val overlap = body.radius + other.radius - offset.length
        if (overlap <= 0f) return
        val normal = offset.normalized()
        val share = other.mass / (body.mass + other.mass)
        val target = world.transforms.require(other.entity)
        push(world, transform, normal * (overlap * share))
        push(world, target, normal * (overlap * (share - 1f)))
        val first = world.motions.require(entity)
        val second = world.motions.require(other.entity)
        val relative = first.velocity - second.velocity
        val impulse = -(relative.x * normal.x + relative.y * normal.y)
        if (impulse <= 0f) return
        first.velocity += normal * (impulse * share)
        second.velocity += normal * (impulse * (share - 1f))
        if (impulse > HARD_IMPACT) world.events.publish(GameEvent.Collided(entity, other.entity, impulse, target.position))
    }

    private fun push(world: World, transform: Transform, offset: Vector) {
        val target = world.clamp(transform.position + offset)
        if (world.map.tileAt(target).isWalkable) transform.position = target
    }

    private companion object {
        const val HARD_IMPACT = 3.5f
    }
}
