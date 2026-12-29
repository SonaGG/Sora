package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import kotlin.test.Test

class WindowsCompilerTest : CompilerTest(ProgramHost.WINDOWS) {
    @Test
    fun windows() = checkRecorded("windows")

    @Test
    fun crowding() = checkRecorded("crowding", NORMAL)

    @Test
    fun facts() = checkRecorded("facts")

    @Test
    fun containers() = checkRecorded("containers")

    @Test
    fun fields() = checkRecorded("fields")

    @Test
    fun frames() = checkRecorded("frames")
}
