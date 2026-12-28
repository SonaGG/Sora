package gg.sona.sora.programs

import kotlin.time.TimeSource

fun main(arguments: Array<String>) {
    val program: () -> Long = when (arguments[0]) {
        "sieve" -> ::sieve
        "nbody" -> ::nbody
        "matmul" -> ::matmul
        "trees" -> ::trees
        "shapes" -> ::shapes
        else -> error("unknown program ${arguments[0]}")
    }
    repeat(arguments[1].toInt()) {
        val start = TimeSource.Monotonic.markNow()
        val checksum = program()
        println("${start.elapsedNow().inWholeNanoseconds} $checksum")
    }
}
