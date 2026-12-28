@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.cstr
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.toCStringArray
import vulkan.VK_API_VERSION_1_3
import vulkan.VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU
import vulkan.VK_STRUCTURE_TYPE_APPLICATION_INFO
import vulkan.VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO
import vulkan.VkApplicationInfo
import vulkan.VkInstanceCreateInfo
import vulkan.VkPhysicalDevice
import vulkan.VkPhysicalDeviceProperties
import vulkan.vkCreateInstance
import vulkan.vkDestroyInstance
import vulkan.vkEnumeratePhysicalDevices
import vulkan.vkGetPhysicalDeviceProperties

class Instance : AutoCloseable {
    val handle = created { target ->
        val application = alloc<VkApplicationInfo> {
            sType = VK_STRUCTURE_TYPE_APPLICATION_INFO
            pApplicationName = "Sora games".cstr.getPointer(memScope)
            apiVersion = VK_API_VERSION_1_3
        }
        val extensions = listOf("VK_KHR_surface", "VK_KHR_win32_surface")
        val information = alloc<VkInstanceCreateInfo> {
            sType = VK_STRUCTURE_TYPE_INSTANCE_CREATE_INFO
            pApplicationInfo = application.ptr
            enabledExtensionCount = extensions.size.toUInt()
            ppEnabledExtensionNames = extensions.toCStringArray(memScope)
        }
        vkCreateInstance(information.ptr, null, target)
    }

    fun fastestDevice(): VkPhysicalDevice = memScoped {
        val devices = listed { count, devices -> vkEnumeratePhysicalDevices(handle, count, devices) }
        val properties = alloc<VkPhysicalDeviceProperties>()
        devices.maxBy {
            vkGetPhysicalDeviceProperties(it, properties.ptr)
            if (properties.deviceType == VK_PHYSICAL_DEVICE_TYPE_DISCRETE_GPU) 1 else 0
        }
    }

    override fun close() = vkDestroyInstance(handle, null)
}
