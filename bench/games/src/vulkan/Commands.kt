@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cValuesOf
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import vulkan.*

class Commands(private val device: Device) : AutoCloseable {
    private val pool = created { target ->
        val information = alloc<VkCommandPoolCreateInfo> {
            sType = VK_STRUCTURE_TYPE_COMMAND_POOL_CREATE_INFO
            queueFamilyIndex = device.family
        }
        vkCreateCommandPool(device.handle, information.ptr, null, target)
    }

    val handle = created { target ->
        val information = alloc<VkCommandBufferAllocateInfo> {
            sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_ALLOCATE_INFO
            commandPool = pool
            level = VK_COMMAND_BUFFER_LEVEL_PRIMARY
            commandBufferCount = 1u
        }
        vkAllocateCommandBuffers(device.handle, information.ptr, target)
    }

    val fence = created { target ->
        val information = alloc<VkFenceCreateInfo> {
            sType = VK_STRUCTURE_TYPE_FENCE_CREATE_INFO
            flags = VK_FENCE_CREATE_SIGNALED_BIT
        }
        vkCreateFence(device.handle, information.ptr, null, target)
    }

    fun await() = check(vkWaitForFences(device.handle, 1u, cValuesOf(fence), VK_TRUE, ULong.MAX_VALUE))

    fun begin() = memScoped {
        check(vkResetFences(device.handle, 1u, cValuesOf(fence)))
        check(vkResetCommandPool(device.handle, pool, 0u))
        val information = alloc<VkCommandBufferBeginInfo> {
            sType = VK_STRUCTURE_TYPE_COMMAND_BUFFER_BEGIN_INFO
            flags = VK_COMMAND_BUFFER_USAGE_ONE_TIME_SUBMIT_BIT
        }
        check(vkBeginCommandBuffer(handle, information.ptr))
    }

    fun end() = check(vkEndCommandBuffer(handle))

    fun transition(image: VkImage, from: VkImageLayout, to: VkImageLayout) = memScoped {
        val barrier = alloc<VkImageMemoryBarrier2> {
            sType = VK_STRUCTURE_TYPE_IMAGE_MEMORY_BARRIER_2
            srcStageMask = VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT
            srcAccessMask = VK_ACCESS_2_MEMORY_WRITE_BIT
            dstStageMask = VK_PIPELINE_STAGE_2_ALL_COMMANDS_BIT
            dstAccessMask = VK_ACCESS_2_MEMORY_READ_BIT or VK_ACCESS_2_MEMORY_WRITE_BIT
            oldLayout = from
            newLayout = to
            this.image = image
            subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT
            subresourceRange.levelCount = 1u
            subresourceRange.layerCount = 1u
        }
        val dependency = alloc<VkDependencyInfo> {
            sType = VK_STRUCTURE_TYPE_DEPENDENCY_INFO
            imageMemoryBarrierCount = 1u
            pImageMemoryBarriers = barrier.ptr
        }
        vkCmdPipelineBarrier2(handle, dependency.ptr)
    }

    override fun close() {
        vkDestroyFence(device.handle, fence, null)
        vkDestroyCommandPool(device.handle, pool, null)
    }
}
