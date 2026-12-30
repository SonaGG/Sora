package gg.sona.sora.concurrent

internal expect fun processorCount(): Int

internal expect fun startThread(name: String, action: () -> Unit)

internal expect fun createParker(): Parker
