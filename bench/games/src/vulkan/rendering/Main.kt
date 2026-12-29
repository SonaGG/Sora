@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.rendering

import gg.sona.sora.games.common.Checksum
import gg.sona.sora.games.loop.FrameLoop
import gg.sona.sora.games.vulkan.Device
import gg.sona.sora.games.vulkan.Instance
import gg.sona.sora.games.vulkan.OffscreenTarget
import gg.sona.sora.games.vulkan.Renderer
import gg.sona.sora.games.vulkan.Swapchain
import gg.sona.sora.games.vulkan.Window
import gg.sona.sora.games.world.World
import kotlinx.cinterop.ExperimentalForeignApi

private const val WIDTH = 1280
private const val HEIGHT = 720
private const val POPULATION = 10_000
private const val FRAMES_PER_STEP = 4
private const val CHECK_INTERVAL = 64

fun main(arguments: Array<String>) {
    val shaders = arguments[0]
    val window = if ("window" in arguments) Window("Sora", WIDTH, HEIGHT) else null
    val loop = FrameLoop(arguments.drop(1).filter { it != "window" }.toTypedArray(), 2000)
    Instance().use { instance ->
        Device(instance).use { device ->
            println("device ${device.name}")
            if (window == null) renderOffscreen(device, shaders, loop) else renderWindow(instance, device, window, shaders, loop)
        }
    }
    window?.close()
}

private fun renderOffscreen(device: Device, shaders: String, loop: FrameLoop) {
    val checksum = Checksum()
    OffscreenTarget(device, WIDTH.toUInt(), HEIGHT.toUInt()).use { target ->
        val world = World(POPULATION)
        Renderer(device, target, shaders, world).use { renderer ->
            render(loop, renderer, world, checksum)
            device.awaitIdle()
            target.addTo(checksum, loop.last)
        }
    }
    loop.report(checksum)
}

private fun renderWindow(instance: Instance, device: Device, window: Window, shaders: String, loop: FrameLoop) {
    val checksum = Checksum()
    Swapchain(instance, device, window).use { target ->
        val world = World(POPULATION)
        Renderer(device, target, shaders, world).use { renderer -> render(loop, renderer, world, checksum, window::handleMessages) }
    }
    loop.report(checksum)
}

private fun render(loop: FrameLoop, renderer: Renderer, world: World, checksum: Checksum, prepare: () -> Unit = {}) {
    loop.run({ frame ->
        prepare()
        if (frame % FRAMES_PER_STEP == 0) world.step()
        renderer.await(frame)
        if (frame % CHECK_INTERVAL == 0) renderer.addTo(checksum, frame)
    }) { frame -> renderer.draw(world, frame, (frame % FRAMES_PER_STEP).toFloat() / FRAMES_PER_STEP) }
    checksum.add(renderer.draws)
}
