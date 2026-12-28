package gg.sona.sora.conformance

import java.nio.file.Path

class KlibResult(val klibs: List<Path>, val failure: String?) {
    val failingTests: Set<Int>
        get() = LOCATION.findAll(failure.orEmpty()).mapTo(sortedSetOf()) { it.groupValues[1].toInt() }

    val firstError: String
        get() = failure.orEmpty().lineSequence().firstOrNull { ERROR in it }?.substringAfter(ERROR)?.trim() ?: failure.orEmpty().lines().first()

    private companion object {
        const val ERROR = "error: "
        val LOCATION = Regex("""(?m)^.*?[/\\]src[/\\](\d+)[/\\][^\n]*?:\d+:\d+: error: """)
    }
}
