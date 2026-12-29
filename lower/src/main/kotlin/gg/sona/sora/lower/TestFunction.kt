package gg.sona.sora.lower

internal class TestFunction(
    val function: Declaration,
    val role: TestRole,
    val receiver: Declaration?,
    val isIgnored: Boolean,
    val isInherited: Boolean,
)
