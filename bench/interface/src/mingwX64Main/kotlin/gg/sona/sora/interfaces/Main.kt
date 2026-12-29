@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.interfaces

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.refTo
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fwrite

fun main(arguments: Array<String>) {
    val frames = arguments.getOrNull(0)?.toInt() ?: 3000
    val warmup = arguments.getOrNull(1)?.toInt() ?: 600
    Measurement(frames, warmup) { image -> arguments.getOrNull(2)?.let { write(it, image) } }.run { RootHost(1280, 720, it) }
}

private fun write(path: String, bytes: ByteArray) {
    val file = checkNotNull(fopen(path, "wb")) { "Cannot open $path" }
    fwrite(bytes.refTo(0), 1u, bytes.size.toULong(), file)
    fclose(file)
}
