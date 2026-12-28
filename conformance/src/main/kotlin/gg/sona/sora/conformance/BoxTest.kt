package gg.sona.sora.conformance

data class BoxTest(val id: String, val directives: Directives, val modules: List<TestModule>) {
    val isMultiplatform: Boolean get() = "+MultiPlatformProjects" in directives.words("LANGUAGE")

    val checksAssertions: Boolean get() = "always-disable" !in directives.words("ASSERTIONS_MODE")

    val requiresCastChecks: Boolean get() = directives.lines("FREE_COMPILER_ARGS").any { "-Xbinary=genericSafeCasts=true" in it }
}
