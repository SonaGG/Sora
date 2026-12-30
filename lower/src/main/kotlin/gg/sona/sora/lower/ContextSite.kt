package gg.sona.sora.lower

internal class ContextSite(val callee: Int, val arguments: IntArray, val result: Int, val fallback: () -> Int, val whenHollow: () -> Int) : FlowSite(arguments[0])
