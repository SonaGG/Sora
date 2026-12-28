package gg.sona.sora.conformance

object ExitCode {
    private val NAMES = mapOf(
        0x80000003.toInt() to "breakpoint trap",
        0xC0000005.toInt() to "access violation",
        0xC00000FD.toInt() to "stack overflow",
        0xC0000094.toInt() to "integer division by zero",
        0xC000001D.toInt() to "illegal instruction",
        0xC0000409.toInt() to "fail fast",
        0xC0000374.toInt() to "heap corruption",
    )

    fun describe(code: Int): String = NAMES[code] ?: "exit code $code"
}
