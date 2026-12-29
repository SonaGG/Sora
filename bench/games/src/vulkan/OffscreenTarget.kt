@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import gg.sona.sora.games.common.Checksum
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.IntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValuesOf
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import vulkan.*

class OffscreenTarget(private val device: Device, override val width: UInt, override val height: UInt) : FrameTarget {
    private val images = List(Renderer.FRAMES) { ColorTarget(device, width, height) }
    override val format = VK_FORMAT_R8G8B8A8_UNORM
    override val finalLayout = VK_IMAGE_LAYOUT_TRANSFER_SRC_OPTIMAL

    override fun acquire(frame: Int) = images[frame % images.size].surface

    override fun submit(frame: Int, commands: VkCommandBuffer, fence: VkFence) = memScoped {
        val information = alloc<VkSubmitInfo> {
            sType = VK_STRUCTURE_TYPE_SUBMIT_INFO
            commandBufferCount = 1u
            pCommandBuffers = cValuesOf(commands).getPointer(memScope)
        }
        check(vkQueueSubmit(device.queue, 1u, information.ptr, fence))
    }

    fun addTo(checksum: Checksum, frame: Int) {
        val pixels = width * height
        val purpose = VK_BUFFER_USAGE_TRANSFER_DST_BIT
        HostBuffer(device, pixels.toULong() * 4u, purpose, VK_MEMORY_PROPERTY_HOST_CACHED_BIT).use { buffer ->
            Commands(device).use { commands ->
                commands.begin()
                copy(commands, buffer, acquire(frame))
                commands.end()
                submit(frame, commands.handle, commands.fence)
                commands.await()
            }
            val colors = buffer.address.reinterpret<IntVar>()
            repeat(pixels.toInt()) { checksum.add(colors[it]) }
        }
    }

    override fun close() = images.forEach { it.close() }

    private fun copy(commands: Commands, buffer: HostBuffer, surface: RenderSurface) = memScoped {
        val region = alloc<VkBufferImageCopy> {
            imageSubresource.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT
            imageSubresource.layerCount = 1u
            imageExtent.width = width
            imageExtent.height = height
            imageExtent.depth = 1u
        }
        vkCmdCopyImageToBuffer(commands.handle, surface.image, finalLayout, buffer.handle, 1u, region.ptr)
    }
}
