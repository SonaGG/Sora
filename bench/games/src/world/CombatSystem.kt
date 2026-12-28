package gg.sona.sora.games.world

class CombatSystem : GameSystem {
    override fun update(world: World) = world.weapons.forEach { entity, weapon ->
        if (weapon.readyAt > world.tick) return@forEach
        val chase = world.minds.require(entity).behavior as? Behavior.Chase ?: return@forEach
        val target = world.transforms[chase.target] ?: return@forEach
        if (target.position.distanceTo(world.transforms.require(entity).position) <= weapon.range) {
            weapon.readyAt = world.tick + weapon.cooldown
            strike(world, entity, chase.target, weapon.damage.random(world.random), target.position)
        }
    }

    private fun strike(world: World, attacker: Int, target: Int, amount: Int, place: Vector) {
        val health = world.healths.require(target)
        if (!health.isAlive) return
        health.current = (health.current - amount).coerceAtLeast(0)
        world.events.publish(GameEvent.Damaged(attacker, target, amount, place))
        if (!health.isAlive) world.events.publish(GameEvent.Died(target, world.teams.require(target), attacker, place))
    }
}
