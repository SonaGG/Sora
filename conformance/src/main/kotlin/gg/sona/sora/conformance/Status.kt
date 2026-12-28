package gg.sona.sora.conformance

enum class Status(val title: String) {
    PASSED("passed"),
    WRONG_RESULT("wrong result"),
    CRASHED("crashed"),
    TIMED_OUT("timed out"),
    UNSUPPORTED("rejected as unsupported"),
    COMPILER_ERROR("compiler error"),
}
