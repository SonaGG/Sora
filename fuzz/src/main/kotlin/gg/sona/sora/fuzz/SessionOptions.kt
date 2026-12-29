package gg.sona.sora.fuzz

import kotlin.time.Duration
import kotlin.time.Duration.Companion.minutes

class SessionOptions(
    val seed: Long,
    val count: Long,
    val duration: Duration,
    val batch: Int,
    val shrinks: Boolean,
    val separately: Boolean,
    val variants: List<Variant>,
) {
    companion object {
        fun parse(arguments: List<String>, variants: List<Variant>): SessionOptions {
            val values = arguments.associate { it.removePrefix("--").substringBefore('=') to it.substringAfter('=', "") }
            return SessionOptions(
                seed = values["seed"]?.toLong() ?: 1,
                count = values["count"]?.toLong() ?: 200,
                duration = values["minutes"]?.toInt()?.minutes ?: Duration.INFINITE,
                batch = values["batch"]?.toInt() ?: 40,
                separately = "separate" in values,
                shrinks = "keep" !in values,
                variants = variants,
            )
        }
    }
}
