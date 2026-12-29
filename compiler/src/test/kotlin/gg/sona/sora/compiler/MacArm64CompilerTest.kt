package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import kotlin.test.Test

class MacArm64CompilerTest : CompilerTest(ProgramHost.MACOS_ARM64) {
    @Test
    fun containers() = checkRecorded("containers")

    @Test
    fun fields() = checkRecorded("fields")
}
