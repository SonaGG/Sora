package gg.sona.sora.conformance

data class TestResult(val id: String, val outcome: Outcome, val reason: String, val isAlone: Boolean, val batchedStatus: Status?)
