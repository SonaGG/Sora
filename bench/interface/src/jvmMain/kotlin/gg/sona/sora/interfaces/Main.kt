package gg.sona.sora.interfaces

fun main(arguments: Array<String>) {
    val frames = arguments.getOrNull(0)?.toInt() ?: 3000
    val warmup = arguments.getOrNull(1)?.toInt() ?: 600
    Measurement(frames, warmup).run { SceneHost(1280, 720, it) }
}
