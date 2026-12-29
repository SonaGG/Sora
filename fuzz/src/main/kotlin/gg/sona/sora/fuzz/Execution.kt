package gg.sona.sora.fuzz

data class Execution(val code: Int?, val output: String) {
    fun describe(): String = "exit code ${code ?: "none, timed out"}\n$output"
}
