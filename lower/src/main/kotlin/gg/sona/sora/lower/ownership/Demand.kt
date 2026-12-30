package gg.sona.sora.lower.ownership

internal data class Demand(val name: String, val mode: Mode, val lambda: LambdaUse? = null, val received: Mode = Mode.SHARED)
