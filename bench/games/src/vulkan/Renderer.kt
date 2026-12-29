@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import gg.sona.sora.games.common.Checksum
import gg.sona.sora.games.world.World
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cValuesOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.set
import vulkan.*

class Renderer(private val device: Device, private val target: FrameTarget, shaders: String, world: World) : AutoCloseable {
    private val pipeline = Pipeline(device, shaders, target.format)
    private val commands = List(FRAMES) { Commands(device) }
    private val buffers = List(FRAMES) { instanceBuffer() }
    private val writers = buffers.map { InstanceWriter(it.address) }
    private val scenery = instanceBuffer()
    private val walls = InstanceWriter(scenery.address).also { it.writeWalls(world) }.count

    var draws = 0L
        private set

    fun await(frame: Int) = commands[frame % FRAMES].await()

    fun draw(world: World, frame: Int, blend: Float) {
        val slot = frame % FRAMES
        val writer = writers[slot]
        writer.writeWorld(world, blend)
        val surface = target.acquire(frame)
        with(commands[slot]) {
            begin()
            transition(surface.image, VK_IMAGE_LAYOUT_UNDEFINED, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL)
            beginRendering(handle, surface)
            drawBatches(handle, scenery, walls, walls, frame)
            drawBatches(handle, buffers[slot], writer.count, BATCH, frame)
            vkCmdEndRendering(handle)
            transition(surface.image, VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL, target.finalLayout)
            end()
            target.submit(frame, handle, fence)
        }
    }

    fun addTo(checksum: Checksum, frame: Int) = writers[frame % FRAMES].addTo(checksum)

    override fun close() {
        device.awaitIdle()
        (buffers + scenery).forEach { it.close() }
        commands.forEach { it.close() }
        pipeline.close()
    }

    private fun beginRendering(buffer: VkCommandBuffer, surface: RenderSurface) = memScoped {
        val attachment = alloc<VkRenderingAttachmentInfo> {
            sType = VK_STRUCTURE_TYPE_RENDERING_ATTACHMENT_INFO
            imageView = surface.view
            imageLayout = VK_IMAGE_LAYOUT_COLOR_ATTACHMENT_OPTIMAL
            loadOp = VK_ATTACHMENT_LOAD_OP_CLEAR
            storeOp = VK_ATTACHMENT_STORE_OP_STORE
            clearValue.color.float32[1] = 0.1f
        }
        val information = alloc<VkRenderingInfo> {
            sType = VK_STRUCTURE_TYPE_RENDERING_INFO
            renderArea.extent.width = target.width
            renderArea.extent.height = target.height
            layerCount = 1u
            colorAttachmentCount = 1u
            pColorAttachments = attachment.ptr
        }
        vkCmdBeginRendering(buffer, information.ptr)
        val viewport = alloc<VkViewport> {
            width = target.width.toFloat()
            height = target.height.toFloat()
            maxDepth = 1f
        }
        vkCmdSetViewport(buffer, 0u, 1u, viewport.ptr)
        vkCmdSetScissor(buffer, 0u, 1u, information.renderArea.ptr)
    }

    private fun drawBatches(buffer: VkCommandBuffer, instances: HostBuffer, count: Int, size: Int, frame: Int) {
        for (first in 0 until count step size) {
            if (first % (size * BATCHES_PER_BINDING) == 0) {
                vkCmdBindPipeline(buffer, VK_PIPELINE_BIND_POINT_GRAPHICS, pipeline.handle)
                vkCmdBindVertexBuffers(buffer, 0u, 1u, cValuesOf(instances.handle), cValuesOf(0uL))
            }
            pushConstants(buffer, frame, first / size)
            vkCmdDraw(buffer, 6u, minOf(size, count - first).toUInt(), 0u, first.toUInt())
            draws++
        }
    }

    private fun pushConstants(buffer: VkCommandBuffer, frame: Int, batch: Int) = memScoped {
        val constants = allocArray<FloatVar>(8)
        val zoom = 2f / World.SIZE
        constants[0] = World.SIZE / 2f
        constants[1] = World.SIZE / 2f
        constants[2] = zoom * target.height.toFloat() / target.width.toFloat()
        constants[3] = zoom
        val pulse = 0.8f + (frame + batch) % 32 / 160f
        repeat(3) { constants[4 + it] = pulse }
        constants[7] = 1f
        vkCmdPushConstants(buffer, pipeline.layout, VK_SHADER_STAGE_VERTEX_BIT, 0u, Pipeline.CONSTANTS_SIZE, constants)
    }

    private fun instanceBuffer() =
        HostBuffer(device, (InstanceWriter.LIMIT * InstanceWriter.STRIDE).toULong(), VK_BUFFER_USAGE_VERTEX_BUFFER_BIT)

    companion object {
        const val FRAMES = 2
        private const val BATCH = 16
        private const val BATCHES_PER_BINDING = 32
    }
}
