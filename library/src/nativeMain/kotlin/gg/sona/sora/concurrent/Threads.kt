@file:OptIn(ExperimentalNativeApi::class, ObsoleteWorkersApi::class)

package gg.sona.sora.concurrent

import kotlin.experimental.ExperimentalNativeApi
import kotlin.native.concurrent.ObsoleteWorkersApi
import kotlin.native.concurrent.Worker

internal actual fun processorCount(): Int = Platform.getAvailableProcessors()

internal actual fun startThread(name: String, action: () -> Unit) {
    Worker.start(name = name).executeAfter(0L, action)
}
