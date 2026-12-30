@file:OptIn(ExperimentalForeignApi::class)

package gg.sona.sora.concurrent

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.nativeHeap
import kotlinx.cinterop.toCPointer
import kotlinx.cinterop.toLong

private const val ALIGNMENT = 16

internal actual fun allocateMemory(bytes: Long): Long = nativeHeap.alloc(bytes, ALIGNMENT).rawPtr.toLong()

internal actual fun releaseMemory(address: Long) {
    nativeHeap.free(checkNotNull(address.toCPointer<ByteVar>()).rawValue)
}
