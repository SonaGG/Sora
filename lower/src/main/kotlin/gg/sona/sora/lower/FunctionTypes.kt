package gg.sona.sora.lower

internal class FunctionTypes(parameterCount: Int, isOpen: Boolean) {
    val parameters = Array(parameterCount) { if (isOpen) TypeSet.UNKNOWN else TypeSet.EMPTY }
    val callers = LinkedHashSet<Int>()
    var result = TypeSet.EMPTY
    var isQueued = false
}
