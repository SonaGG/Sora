@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import vulkan.VkFence
import vulkan.VkFormat
import vulkan.VkImageLayout
import vulkan.VkCommandBuffer

interface FrameTarget : AutoCloseable {
    val width: UInt
    val height: UInt
    val format: VkFormat
    val finalLayout: VkImageLayout

    fun acquire(frame: Int): RenderSurface

    fun submit(frame: Int, commands: VkCommandBuffer, fence: VkFence)
}
