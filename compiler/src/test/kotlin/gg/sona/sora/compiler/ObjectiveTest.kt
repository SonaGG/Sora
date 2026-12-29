package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.Test

abstract class ObjectiveTest(host: ProgramHost) : ProgramTest(host) {
    @Test
    fun foundation() = checkRecorded("foundation")

    @Test
    fun lists() = checkRecorded("objectlists")

    @Test
    fun blocks() = checkRecorded("objectblocks")

    @Test
    fun subclasses() = checkRecorded("subclasses")
}
