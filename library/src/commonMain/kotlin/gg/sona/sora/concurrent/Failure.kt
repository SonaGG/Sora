package gg.sona.sora.concurrent

internal class Failure(val exception: Throwable, val next: Failure?)
