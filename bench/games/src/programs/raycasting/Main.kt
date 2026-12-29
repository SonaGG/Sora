package gg.sona.sora.games.raycasting

import gg.sona.sora.games.common.Checksum
import gg.sona.sora.games.loop.FrameLoop
import gg.sona.sora.games.raycaster.Camera
import gg.sona.sora.games.raycaster.Canvas
import gg.sona.sora.games.raycaster.Level
import gg.sona.sora.games.raycaster.SceneRenderer
import gg.sona.sora.games.raycaster.Textures
import kotlin.random.Random

fun main(arguments: Array<String>) {
    val random = Random(7)
    val canvas = Canvas(960, 540)
    val renderer = SceneRenderer(Level(random), Textures(random), canvas)
    val checksum = Checksum()
    val loop = FrameLoop(arguments, 2000)
    loop.run { frame ->
        renderer.render(Camera.at(frame), frame)
        checksum.add(canvas.pixels[(frame * 7919) % canvas.pixels.size])
    }
    canvas.addTo(checksum)
    loop.report(checksum)
}
