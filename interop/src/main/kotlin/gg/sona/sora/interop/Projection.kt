package gg.sona.sora.interop

internal enum class Projection(val prefix: String, val code: Int) {
    IN("in|", 2),
    OUT("out|", 3),
    INVARIANT("", 1),
    STAR("*", 0),
}
