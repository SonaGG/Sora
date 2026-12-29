@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.games.vulkan

import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.addressOf
import kotlinx.cinterop.convert
import kotlinx.cinterop.usePinned
import platform.posix.SEEK_END
import platform.posix.SEEK_SET
import platform.posix.fclose
import platform.posix.fopen
import platform.posix.fread
import platform.posix.fseek
import platform.posix.ftell

fun readFile(path: String): ByteArray {
    val file = checkNotNull(fopen(path, "rb")) { "Cannot open $path" }
    fseek(file, 0, SEEK_END)
    val bytes = ByteArray(ftell(file))
    fseek(file, 0, SEEK_SET)
    val count = bytes.usePinned { fread(it.addressOf(0), 1u, bytes.size.convert(), file) }
    fclose(file)
    check(count.toInt() == bytes.size) { "Cannot read $path" }
    return bytes
}
