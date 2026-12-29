package gg.sona.sora.lower

internal class CallSite(val selector: Selector, val arguments: IntArray, val result: Int) : FlowSite(arguments[0])
