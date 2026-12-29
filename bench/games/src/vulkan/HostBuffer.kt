@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import vulkan.VK_MEMORY_PROPERTY_HOST_COHERENT_BIT
import vulkan.VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT
import vulkan.VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO
import vulkan.VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO
import vulkan.VkBufferCreateInfo
import vulkan.VkMemoryAllocateInfo
import vulkan.VkMemoryRequirements
import vulkan.vkAllocateMemory
import vulkan.vkBindBufferMemory
import vulkan.vkCreateBuffer
import vulkan.vkDestroyBuffer
import vulkan.vkFreeMemory
import vulkan.vkGetBufferMemoryRequirements
import vulkan.vkMapMemory

class HostBuffer(private val device: Device, private val bytes: ULong, purpose: UInt, properties: UInt = 0u) : AutoCloseable {
    val handle = created { target ->
        val information = alloc<VkBufferCreateInfo> {
            sType = VK_STRUCTURE_TYPE_BUFFER_CREATE_INFO
            size = bytes
            usage = purpose
        }
        vkCreateBuffer(device.handle, information.ptr, null, target)
    }

    private val memory = created { target ->
        val requirements = alloc<VkMemoryRequirements>()
        vkGetBufferMemoryRequirements(device.handle, handle, requirements.ptr)
        val visible = VK_MEMORY_PROPERTY_HOST_VISIBLE_BIT or VK_MEMORY_PROPERTY_HOST_COHERENT_BIT or properties
        val information = alloc<VkMemoryAllocateInfo> {
            sType = VK_STRUCTURE_TYPE_MEMORY_ALLOCATE_INFO
            allocationSize = requirements.size
            memoryTypeIndex = device.memoryType(requirements.memoryTypeBits, visible)
        }
        vkAllocateMemory(device.handle, information.ptr, null, target)
    }

    val address: COpaquePointer = memScoped {
        check(vkBindBufferMemory(device.handle, handle, memory, 0u))
        created { vkMapMemory(device.handle, memory, 0u, bytes, 0u, it) }
    }

    override fun close() {
        vkDestroyBuffer(device.handle, handle, null)
        vkFreeMemory(device.handle, memory, null)
    }
}
