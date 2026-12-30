package gg.sona.sora.compiler

import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.Nested
import kotlin.test.Test

abstract class LanguageVersionTest(private val host: ProgramHost) {
    @Nested
    inner class Language22 : Programs("language-2.2")

    @Nested
    inner class Language22Undescribed : Programs("language-2.2-undescribed")

    @Nested
    inner class Language23 : Programs("language-2.3")

    @Nested
    inner class Language23Inlined : Programs("language-2.3-inlined")

    @Nested
    inner class Language24Plain : Programs("language-2.4-plain")

    @Nested
    inner class OlderLibrary : Mixture("2.3", "2.4")

    @Nested
    inner class OlderProgram : Mixture("2.4", "2.3")

    abstract inner class Programs(name: String) : ProgramTest(host) {
        override val extras = listOf("$name.klib")

        @Test
        fun older() = checkRecorded("older")

        @Test
        fun captured() = checkRecorded("captured")

        @Test
        fun overloads() = check("overloads", "value text", "number 4", "2")
    }

    abstract inner class Mixture(library: String, program: String) : ProgramTest(host) {
        override val extras = listOf("mixed-library-$library.klib", "mixed-program-$program.klib")

        @Test
        fun mixed() = checkRecorded("mixed")
    }
}
