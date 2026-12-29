package gg.sona.sora.games.world

import gg.sona.sora.games.world.Behavior.Chase
import gg.sona.sora.games.world.Behavior.Follow
import gg.sona.sora.games.world.Behavior.Idle
import gg.sona.sora.games.world.Behavior.Wander

class DecisionSystem(private val pathfinder: Pathfinder) : GameSystem {
    private val requests = ArrayDeque<Int>()

    override fun update(world: World) {
        world.minds.forEach { entity, mind ->
            if (mind.decidesAt <= world.tick) {
                mind.decidesAt = world.tick + world.random.nextInt(20, 60)
                decide(world, entity, mind)
            }
            steer(world, entity, mind)
        }
        repeat(PATHS_PER_TICK) { findPath(world, requests.removeFirstOrNull() ?: return) }
    }

    private fun decide(world: World, entity: Int, mind: Mind) {
        val position = world.transforms.require(entity).position
        val team = world.teams.require(entity)
        val enemy = world.grid.near(position, SIGHT).filter { it.team != team }.minByOrNull { it.position.distanceTo(position) }
        mind.behavior = when {
            enemy != null && world.random.nextInt(3) != 0 -> Chase(enemy.entity, world.tick + 90)
            mind.behavior is Follow -> mind.behavior
            world.random.nextInt(8) == 0 -> Idle.also { requests.addLast(entity) }
            else -> Wander(position + Vector(world.random.nextFloat() - 0.5f, world.random.nextFloat() - 0.5f) * 16f)
        }
    }

    private fun steer(world: World, entity: Int, mind: Mind) {
        val position = world.transforms.require(entity).position
        val motion = world.motions.require(entity)
        motion.desired = when (val behavior = mind.behavior) {
            Idle -> Vector.ZERO
            is Wander -> (behavior.goal - position).limited(motion.maximumSpeed * 0.6f)
            is Chase -> chase(world, mind, behavior, position, motion)
            is Follow -> follow(world, entity, mind, behavior, position, motion)
        }
    }

    private fun chase(world: World, mind: Mind, chase: Chase, position: Vector, motion: Motion): Vector {
        val target = world.transforms[chase.target]
        if (target == null || world.tick > chase.givesUpAt) {
            mind.behavior = Idle
            return Vector.ZERO
        }
        return (target.position - position).normalized() * motion.maximumSpeed
    }

    private fun follow(world: World, entity: Int, mind: Mind, follow: Follow, position: Vector, motion: Motion): Vector {
        val next = follow.path.getOrNull(follow.index)
        if (next == null) {
            mind.behavior = Idle
            world.events.publish(GameEvent.Arrived(entity, follow.path.size))
            return Vector.ZERO
        }
        val offset = next.center - position
        if (offset.length < 0.6f) mind.behavior = follow.copy(index = follow.index + 1)
        return offset.normalized() * motion.maximumSpeed
    }

    private fun findPath(world: World, entity: Int) {
        val start = world.map.pointAt(world.transforms[entity]?.position ?: return)
        val reach = -24..24
        val goal = GridPoint(start.x + reach.random(world.random), start.y + reach.random(world.random))
        if (!world.map.isWalkable(goal)) return
        world.minds.require(entity).behavior = Follow(pathfinder.find(start, goal) ?: return, 1)
    }

    private companion object {
        const val SIGHT = 3f
        const val PATHS_PER_TICK = 4
    }
}
