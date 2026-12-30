package gg.sona.sora.concurrent

internal class Waiter(val parker: Parker, val next: Waiter?)
