package gg.sona.sora.interfaces

import java.io.File

fun main(arguments: Array<String>) {
    val frames = arguments.getOrNull(0)?.toInt() ?: 3000
    val warmup = arguments.getOrNull(1)?.toInt() ?: 600
    Measurement(frames, warmup) { image -> arguments.getOrNull(2)?.let { File(it).writeBytes(image) } }.run { SceneHost(1280, 720, it) }
}
