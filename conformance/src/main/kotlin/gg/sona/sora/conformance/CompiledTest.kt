package gg.sona.sora.conformance

import java.nio.file.Path

class CompiledTest(val test: PreparedTest, val klibs: List<Path>, val isAlone: Boolean, val failure: String?) {
    val entry: String get() = "${test.entryPackage}/${PreparedTest.ENTRY_FUNCTION}"
}
