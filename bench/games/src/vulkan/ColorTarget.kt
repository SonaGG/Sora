@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.ptr
import vulkan.VK_FORMAT_R8G8B8A8_UNORM
import vulkan.VK_IMAGE_TILING_OPTIMAL
import vulkan.VK_IMAGE_TYPE_2D
import vulkan.VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
import vulkan.VK_IMAGE_USAGE_TRANSFER_SRC_BIT
import vulkan.VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT
import vulkan.VK_SAMPLE_COUNT_1_BIT
import vulkan.VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO
import vulkan.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO
import vulkan.VkImageCreateInfo
import vulkan.VkMemoryAllocateInfo
import vulkan.VkMemoryRequirements
import vulkan.vkAllocateMemory
import vulkan.vkBindImageMemory
import vulkan.vkCreateImage
import vulkan.vkDestroyImage
import vulkan.vkFreeMemory
import vulkan.vkGetImageMemoryRequirements

class ColorTarget(private val device: Device, val width: UInt, val height: UInt) : AutoCloseable {
    private val image = created { target ->
        val information = alloc<VkImageCreateInfo> {
            sType = VK_STRUCTURE_TYPE_IMAGE_CREATE_INFO
            imageType = VK_IMAGE_TYPE_2D
            format = VK_FORMAT_R8G8B8A8_UNORM
            extent.width = this@ColorTarget.width
            extent.height = this@ColorTarget.height
            extent.depth = 1u
            mipLevels = 1u
            arrayLayers = 1u
            samples = VK_SAMPLE_COUNT_1_BIT
            tiling = VK_IMAGE_TILING_OPTIMAL
            usage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT or VK_IMAGE_USAGE_TRANSFER_SRC_BIT
        }
        vkCreateImage(device.handle, information.ptr, null, target)
    }

    private val memory = created { target ->
        val requirements = alloc<VkMemoryRequirements>()
        vkGetImageMemoryRequirements(device.handle, image, requirements.ptr)
        val information = alloc<VkMemoryAllocateInfo> {
            sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO
            allocationSize = requirements.size
            memoryTypeIndex = device.memoryType(requirements.memoryTypeBits, VK_MEMORY_PROPERTY_DEVICE_LOCAL_BIT)
        }
        vkAllocateMemory(device.handle, information.ptr, null, target)
    }.also { check(vkBindImageMemory(device.handle, image, it, 0u)) }

    val surface = RenderSurface(device, image, VK_FORMAT_R8G8B8A8_UNORM)

    override fun close() {
        surface.close()
        vkDestroyImage(device.handle, image, null)
        vkFreeMemory(device.handle, memory, null)
    }
}
