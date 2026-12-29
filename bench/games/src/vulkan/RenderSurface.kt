@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.ptr
import vulkan.VK_IMAGE_ASPECT_COLOR_BIT
import vulkan.VK_IMAGE_VIEW_TYPE_2D
import vulkan.VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO
import vulkan.VkFormat
import vulkan.VkImage
import vulkan.VkImageViewCreateInfo
import vulkan.vkCreateImageView
import vulkan.vkDestroyImageView

class RenderSurface(private val device: Device, val image: VkImage, pixelFormat: VkFormat) : AutoCloseable {
    val view = created { target ->
        val information = alloc<VkImageViewCreateInfo> {
            sType = VK_STRUCTURE_TYPE_IMAGE_VIEW_CREATE_INFO
            image = this@RenderSurface.image
            viewType = VK_IMAGE_VIEW_TYPE_2D
            format = pixelFormat
            subresourceRange.aspectMask = VK_IMAGE_ASPECT_COLOR_BIT
            subresourceRange.levelCount = 1u
            subresourceRange.layerCount = 1u
        }
        vkCreateImageView(device.handle, information.ptr, null, target)
    }

    override fun close() = vkDestroyImageView(device.handle, view, null)
}
