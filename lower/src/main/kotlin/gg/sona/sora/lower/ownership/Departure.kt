package gg.sona.sora.lower.ownership

internal enum class Departure(val past: String) {
    MOVED("moved"),
    CLOSED("closed"),
    SENT("moved into a job"),
    SUSPENDED("borrowed across a suspension"),
}
