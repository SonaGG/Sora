package gg.sona.sora.concurrent

internal actual fun allocateMemory(bytes: Long): Long = throw UnsupportedOperationException("Native memory")

internal actual fun releaseMemory(address: Long): Unit = throw UnsupportedOperationException("Native memory")
