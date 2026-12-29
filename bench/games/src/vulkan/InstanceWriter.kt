@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import gg.sona.sora.games.common.Checksum
import gg.sona.sora.games.world.Tile
import gg.sona.sora.games.world.Vector
import gg.sona.sora.games.world.GridPoint
import gg.sona.sora.games.world.World
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.get
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.set

class InstanceWriter(target: COpaquePointer) {
    private val floats = target.reinterpret<FloatVar>()
    private val integers = target.reinterpret<IntVar>()

    var count = 0
        private set

    fun writeWorld(world: World, blend: Float) {
        count = 0
        world.transforms.forEach { entity, transform ->
            val velocity = world.motions.require(entity).velocity
            val position = transform.position + velocity * (World.STEP * blend)
            write(position, transform.facing, world.bodies.require(entity).radius, world.teams.require(entity).color)
        }
        for (particle in world.particles.particles) {
            if (count == LIMIT) return
            write(particle.position, UPRIGHT, 0.05f + particle.life * 0.002f, particle.color)
        }
    }

    fun writeWalls(world: World) {
        count = 0
        for (y in 0 until World.SIZE) for (x in 0 until World.SIZE) {
            val point = GridPoint(x, y)
            when (world.map[point]) {
                Tile.WALL -> write(point.center, UPRIGHT, 0.5f, 0x605850)
                Tile.SWAMP -> write(point.center, UPRIGHT, 0.5f, 0x304020)
                Tile.GRASS -> Unit
            }
        }
    }

    fun addTo(checksum: Checksum) = repeat(count * STRIDE / Int.SIZE_BYTES) { checksum.add(integers[it]) }

    private fun write(position: Vector, facing: Vector, size: Float, color: Int) {
        val index = count++ * (STRIDE / Float.SIZE_BYTES)
        floats[index] = position.x
        floats[index + 1] = position.y
        floats[index + 2] = facing.x
        floats[index + 3] = facing.y
        floats[index + 4] = size
        integers[index + 5] = color or OPAQUE
    }

    companion object {
        const val STRIDE = 24
        const val LIMIT = 100_000
        private const val OPAQUE = 0xFF shl 24
        private val UPRIGHT = Vector(1f, 0f)
    }
}
