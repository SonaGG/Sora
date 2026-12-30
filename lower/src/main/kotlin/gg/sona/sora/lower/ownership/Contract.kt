package gg.sona.sora.lower.ownership

internal class Contract(
    val name: String,
    val demands: List<Demand>,
    val result: Mode,
    val isSuspending: Boolean = false,
    val isClosing: Boolean = false,
    val neverReturns: Boolean = false,
    val isHarmless: Boolean = false,
    val isGuard: Boolean = false,
    val isGeneric: Boolean = false,
)
