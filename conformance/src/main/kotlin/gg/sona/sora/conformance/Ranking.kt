package gg.sona.sora.conformance

data class Ranking(val status: Status, val reason: String, val tests: List<String>) {
    val count: Int get() = tests.size
}
