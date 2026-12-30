package gg.sona.sora.concurrent

internal expect fun allocateMemory(bytes: Long): Long

internal expect fun releaseMemory(address: Long)
