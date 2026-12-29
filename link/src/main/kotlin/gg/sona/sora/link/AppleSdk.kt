package gg.sona.sora.link

internal object AppleSdk {
    val path: String by lazy { System.getenv("SDKROOT")?.takeIf(String::isNotBlank) ?: ask() }

    private fun ask(): String {
        val process = ProcessBuilder("xcrun", "--sdk", "macosx", "--show-sdk-path").redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val answer = process.inputReader().use { it.readText().trim() }
        check(process.waitFor() == 0 && answer.isNotEmpty()) { "The macOS SDK is missing: install the Xcode command line tools" }
        return answer
    }
}
