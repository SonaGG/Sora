package gg.sona.sora.conformance

object Family {
    private val STAGES = listOf(
        "Suspending function", "External function", "Omitted argument", "Value class", "Throwing", "Type operator", "Conversion", "Intrinsic",
        "Built-in", "Generated body", "Direct call to abstract", "Choosing between inherited overloads",
    )

    fun of(status: Status, reason: String): String = when {
        status == Status.UNSUPPORTED && "was not found in any library" in reason -> "Symbol not found"
        status == Status.UNSUPPORTED -> STAGES.firstOrNull(reason::startsWith) ?: reason.substringBefore(" in ")
        status == Status.CRASHED -> reason.substringBefore(':')
        status == Status.COMPILER_ERROR -> reason.substringBefore(": ")
        status == Status.TIMED_OUT -> "Program did not finish"
        else -> "box() did not return OK"
    }
}
