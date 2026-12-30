package gg.sona.sora.client

object StockFallback {
    private const val BINARY = "-Xbinary="

    fun isRefused(arguments: List<String>): Boolean =
        arguments.any { argument -> argument.startsWith(BINARY) && argument.removePrefix(BINARY).split(',').any { it.replace(" ", "").equals("gc=noop", ignoreCase = true) } }

    fun refusal(reason: String): String = "gc=noop needs Sora, but Sora can not compile this program: $reason"
}
