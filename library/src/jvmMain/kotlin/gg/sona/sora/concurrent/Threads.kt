package gg.sona.sora.concurrent

import kotlin.concurrent.thread

internal actual fun processorCount(): Int = Runtime.getRuntime().availableProcessors()

internal actual fun startThread(name: String, action: () -> Unit) {
    thread(isDaemon = true, name = name, block = action)
}

internal actual fun createParker(): Parker = SemaphoreParker()
