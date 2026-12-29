package gg.sona.sora.games.simulation

import gg.sona.sora.games.common.Checksum
import gg.sona.sora.games.loop.FrameLoop
import gg.sona.sora.games.world.World

private const val POPULATION = 10_000

fun main(arguments: Array<String>) {
    val world = World(POPULATION)
    val checksum = Checksum()
    val loop = FrameLoop(arguments, 2000)
    loop.run { frame ->
        val lines = world.step()
        lines.forEach(checksum::add)
        if (frame % 60 == 0) world.addTo(checksum)
    }
    world.addTo(checksum)
    world.step().forEach(::println)
    loop.report(checksum)
}
