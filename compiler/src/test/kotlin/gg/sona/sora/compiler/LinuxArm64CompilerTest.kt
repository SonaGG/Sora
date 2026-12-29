package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import kotlin.test.Test

class LinuxArm64CompilerTest : CompilerTest(ProgramHost.LINUX_ARM64) {
    @Test
    fun containers() = checkRecorded("containers")

    @Test
    fun fields() = checkRecorded("fields")
}
