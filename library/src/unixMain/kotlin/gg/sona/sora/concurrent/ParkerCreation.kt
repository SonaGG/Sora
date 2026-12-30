package gg.sona.sora.concurrent

internal actual fun createParker(): Parker = PosixParker()
