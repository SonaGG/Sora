package gg.sona.sora.lower

internal class CallArguments(val callee: Declaration, val signature: Signature, val defaults: Int?, val values: IntArray, val lent: List<Int> = emptyList())
