@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.FloatVar
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toCStringArray
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import vulkan.VK_QUEUE_GRAPHICS_BIT
import vulkan.VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO
import vulkan.VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO
import vulkan.VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES
import vulkan.VK_TRUE
import vulkan.VkDeviceCreateInfo
import vulkan.VkDeviceQueueCreateInfo
import vulkan.VkPhysicalDeviceMemoryProperties
import vulkan.VkPhysicalDeviceProperties
import vulkan.VkPhysicalDeviceVulkan13Features
import vulkan.VkQueue
import vulkan.VkQueueFamilyProperties
import vulkan.VkQueueVar
import vulkan.vkCreateDevice
import vulkan.vkDestroyDevice
import vulkan.vkDeviceWaitIdle
import vulkan.vkGetDeviceQueue
import vulkan.vkGetPhysicalDeviceMemoryProperties
import vulkan.vkGetPhysicalDeviceProperties
import vulkan.vkGetPhysicalDeviceQueueFamilyProperties

class Device(instance: Instance) : AutoCloseable {
    val physical = instance.fastestDevice()
    val family = graphicsFamily()

    val handle = created { target ->
        val priorities = allocArray<FloatVar>(1) { _: Int -> value = 1f }
        val queues = alloc<VkDeviceQueueCreateInfo> {
            sType = VK_STRUCTURE_TYPE_DEVICE_QUEUE_CREATE_INFO
            queueFamilyIndex = family
            queueCount = 1u
            pQueuePriorities = priorities
        }
        val features = alloc<VkPhysicalDeviceVulkan13Features> {
            sType = VK_STRUCTURE_TYPE_PHYSICAL_DEVICE_VULKAN_1_3_FEATURES
            dynamicRendering = VK_TRUE
            synchronization2 = VK_TRUE
        }
        val information = alloc<VkDeviceCreateInfo> {
            sType = VK_STRUCTURE_TYPE_DEVICE_CREATE_INFO
            pNext = features.ptr
            queueCreateInfoCount = 1u
            pQueueCreateInfos = queues.ptr
            enabledExtensionCount = 1u
            ppEnabledExtensionNames = listOf("VK_KHR_swapchain").toCStringArray(memScope)
        }
        vkCreateDevice(physical, information.ptr, null, target)
    }

    val queue: VkQueue = memScoped {
        val target = alloc<VkQueueVar>()
        vkGetDeviceQueue(handle, family, 0u, target.ptr)
        checkNotNull(target.value)
    }

    val name = memScoped {
        val properties = alloc<VkPhysicalDeviceProperties>()
        vkGetPhysicalDeviceProperties(physical, properties.ptr)
        properties.deviceName.toKString()
    }

    fun memoryType(allowed: UInt, required: UInt): UInt = memScoped {
        val properties = alloc<VkPhysicalDeviceMemoryProperties>()
        vkGetPhysicalDeviceMemoryProperties(physical, properties.ptr)
        (0u until properties.memoryTypeCount).first {
            allowed shr it.toInt() and 1u != 0u && properties.memoryTypes[it.toInt()].propertyFlags and required == required
        }
    }

    fun awaitIdle() = check(vkDeviceWaitIdle(handle))

    override fun close() = vkDestroyDevice(handle, null)

    private fun graphicsFamily(): UInt = memScoped {
        val count = alloc<UIntVar>()
        vkGetPhysicalDeviceQueueFamilyProperties(physical, count.ptr, null)
        val families = allocArray<VkQueueFamilyProperties>(count.value.toInt())
        vkGetPhysicalDeviceQueueFamilyProperties(physical, count.ptr, families)
        (0u until count.value).first { families[it.toInt()].queueFlags and VK_QUEUE_GRAPHICS_BIT != 0u }
    }
}
