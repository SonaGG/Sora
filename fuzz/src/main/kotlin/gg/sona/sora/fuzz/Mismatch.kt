package gg.sona.sora.fuzz

class Mismatch(val candidate: Candidate, val variant: Variant, val expected: Execution?, val actual: Execution?, val message: String?) {
    val isTimeout: Boolean get() = actual != null && actual.code == null
}
