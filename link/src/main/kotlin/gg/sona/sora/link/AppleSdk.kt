package gg.sona.sora.link

internal object AppleSdk {
    val path: String by lazy { System.getenv("SDKROOT")?.takeIf(String::isNotBlank) ?: ask("--show-sdk-path") }

    val compilerLibrary: String by lazy { "${ask("clang", "-print-resource-dir")}/lib/darwin/libclang_rt.osx.a" }

    private fun ask(vararg question: String): String {
        val process = ProcessBuilder(listOf("xcrun", "--sdk", "macosx") + question).redirectError(ProcessBuilder.Redirect.INHERIT).start()
        val answer = process.inputReader().use { it.readText().trim() }
        check(process.waitFor() == 0 && answer.isNotEmpty()) { "The macOS SDK is missing: install the Xcode command line tools" }
        return answer
    }
}
