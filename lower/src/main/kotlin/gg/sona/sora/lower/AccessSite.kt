package gg.sona.sora.lower

internal class AccessSite(holder: Int, val field: Int, val value: Int, val isStore: Boolean) : FlowSite(holder)
