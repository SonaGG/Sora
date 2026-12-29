package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import kotlin.test.Test

class LinuxCompilerTest : CompilerTest(ProgramHost.LINUX) {
    @Test
    fun containers() = checkRecorded("containers")

    @Test
    fun fields() = checkRecorded("fields")
}
