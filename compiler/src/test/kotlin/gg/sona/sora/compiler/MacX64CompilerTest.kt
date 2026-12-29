package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import kotlin.test.Test

class MacX64CompilerTest : CompilerTest(ProgramHost.MACOS_X64) {
    @Test
    fun containers() = checkRecorded("containers")

    @Test
    fun fields() = checkRecorded("fields")
}
