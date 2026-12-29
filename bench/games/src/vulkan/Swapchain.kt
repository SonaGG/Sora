@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.UIntVar
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.cValuesOf
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.value
import vulkan.*

class Swapchain(private val instance: Instance, private val device: Device, private val window: Window) : FrameTarget {
    override val format = VK_FORMAT_B8G8R8A8_UNORM
    override val finalLayout = VK_IMAGE_LAYOUT_PRESENT_SRC_KHR

    private val surface = created { target ->
        val information = alloc<VkWin32SurfaceCreateInfoKHR> {
            sType = VK_STRUCTURE_TYPE_WIN32_SURFACE_CREATE_INFO_KHR
            hinstance = window.module
            hwnd = window.handle
        }
        vkCreateWin32SurfaceKHR(instance.handle, information.ptr, null, target)
    }

    private val size = memScoped {
        val supported = alloc<UIntVar>()
        check(vkGetPhysicalDeviceSurfaceSupportKHR(device.physical, device.family, surface, supported.ptr))
        check(supported.value == VK_TRUE) { "The device cannot present to the window" }
        val capabilities = alloc<VkSurfaceCapabilitiesKHR>()
        check(vkGetPhysicalDeviceSurfaceCapabilitiesKHR(device.physical, surface, capabilities.ptr))
        capabilities.currentExtent.width to capabilities.currentExtent.height
    }

    override val width get() = size.first
    override val height get() = size.second

    private val handle = created { target ->
        val information = alloc<VkSwapchainCreateInfoKHR> {
            sType = VK_STRUCTURE_TYPE_SWAPCHAIN_CREATE_INFO_KHR
            surface = this@Swapchain.surface
            minImageCount = 3u
            imageFormat = format
            imageColorSpace = VK_COLOR_SPACE_SRGB_NONLINEAR_KHR
            imageExtent.width = width
            imageExtent.height = height
            imageArrayLayers = 1u
            imageUsage = VK_IMAGE_USAGE_COLOR_ATTACHMENT_BIT
            preTransform = VK_SURFACE_TRANSFORM_IDENTITY_BIT_KHR
            compositeAlpha = VK_COMPOSITE_ALPHA_OPAQUE_BIT_KHR
            presentMode = presentMode()
            clipped = VK_TRUE
        }
        vkCreateSwapchainKHR(device.handle, information.ptr, null, target)
    }

    private val surfaces = listed { count, images -> vkGetSwapchainImagesKHR(device.handle, handle, count, images) }
        .map { RenderSurface(device, it, format) }
    private val acquired = List(Renderer.FRAMES) { semaphore() }
    private val rendered = surfaces.map { semaphore() }
    private var current = 0

    override fun acquire(frame: Int): RenderSurface = memScoped {
        val index = alloc<UIntVar>()
        val semaphore = acquired[frame % acquired.size]
        val result = vkAcquireNextImageKHR(device.handle, handle, ULong.MAX_VALUE, semaphore, null, index.ptr)
        if (result != VK_SUBOPTIMAL_KHR) check(result)
        current = index.value.toInt()
        surfaces[current]
    }

    override fun submit(frame: Int, commands: VkCommandBuffer, fence: VkFence) = memScoped {
        val finished = cValuesOf(rendered[current]).getPointer(memScope)
        val submission = alloc<VkSubmitInfo> {
            sType = VK_STRUCTURE_TYPE_SUBMIT_INFO
            waitSemaphoreCount = 1u
            pWaitSemaphores = cValuesOf(acquired[frame % acquired.size]).getPointer(memScope)
            pWaitDstStageMask = allocArray<UIntVar>(1) { _: Int -> value = VK_PIPELINE_STAGE_ALL_COMMANDS_BIT }
            commandBufferCount = 1u
            pCommandBuffers = cValuesOf(commands).getPointer(memScope)
            signalSemaphoreCount = 1u
            pSignalSemaphores = finished
        }
        check(vkQueueSubmit(device.queue, 1u, submission.ptr, fence))
        val presentation = alloc<VkPresentInfoKHR> {
            sType = VK_STRUCTURE_TYPE_PRESENT_INFO_KHR
            waitSemaphoreCount = 1u
            pWaitSemaphores = finished
            swapchainCount = 1u
            pSwapchains = cValuesOf(handle).getPointer(memScope)
            pImageIndices = allocArray<UIntVar>(1) { _: Int -> value = current.toUInt() }
        }
        val result = vkQueuePresentKHR(device.queue, presentation.ptr)
        if (result != VK_SUBOPTIMAL_KHR) check(result)
    }

    override fun close() {
        surfaces.forEach { it.close() }
        (acquired + rendered).forEach { vkDestroySemaphore(device.handle, it, null) }
        vkDestroySwapchainKHR(device.handle, handle, null)
        vkDestroySurfaceKHR(instance.handle, surface, null)
    }

    private fun presentMode(): VkPresentModeKHR = memScoped {
        val count = alloc<UIntVar>()
        check(vkGetPhysicalDeviceSurfacePresentModesKHR(device.physical, surface, count.ptr, null))
        val modes = allocArray<UIntVar>(count.value.toInt())
        check(vkGetPhysicalDeviceSurfacePresentModesKHR(device.physical, surface, count.ptr, modes))
        val available = List(count.value.toInt()) { modes[it] }
        listOf(VK_PRESENT_MODE_IMMEDIATE_KHR, VK_PRESENT_MODE_MAILBOX_KHR).firstOrNull(available::contains) ?: VK_PRESENT_MODE_FIFO_KHR
    }

    private fun semaphore() = created { target ->
        val information = alloc<VkSemaphoreCreateInfo> { sType = VK_STRUCTURE_TYPE_SEMAPHORE_CREATE_INFO }
        vkCreateSemaphore(device.handle, information.ptr, null, target)
    }
}
