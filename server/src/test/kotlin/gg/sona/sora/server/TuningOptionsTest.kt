package gg.sona.sora.server

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TuningOptionsTest {
    @Test
    fun usesTheOptionsThatApply() {
        val options = parse(
            "-Xbinary=genericSafeCasts=true",
            "-Xbinary=gcSchedulerType=aggressive",
            "-Xoverride-konan-properties=targetCpu.mingw_x64=x86-64-v3;targetCpuFeatures.mingw_x64=+f16c;targetCpu.linux_x64=znver4",
        )
        assertEquals("x86-64-v3", options.cpu)
        assertEquals("+f16c", options.features)
        assertEquals(true, options.checksCasts)
        assertTrue(options.collectsAlways)
        assertEquals(emptyList(), options.warnings)
    }

    @Test
    fun keepsTheDefaults() {
        val options = parse()
        assertEquals(Target.WINDOWS_X64.baselineCpu, options.cpu)
        assertEquals("", options.features)
        assertNull(options.checksCasts)
        assertFalse(options.collectsAlways)
        assertFalse(options.isSmall)
    }

    @Test
    fun reportsKnownOptionsWithoutEffect() {
        val options = parse("-Xbinary=gc=cms", "-Xbinary=gcSchedulerType=manual", "-Xoverride-konan-properties=llvmInlineThreshold=40")
        assertEquals(listOf("gc=cms", "gcSchedulerType=manual", "llvmInlineThreshold=40").map { "$it has no effect in Sora" }, options.warnings)
        assertFalse(options.collectsAlways)
    }

    @Test
    fun leavesOutTheCollector() {
        val options = parse("-Xbinary=gc=noop")
        assertFalse(options.collects)
        assertEquals(emptyList(), options.warnings)
        assertTrue(parse("-Xbinary=gc=pmcs").collects)
    }

    @Test
    fun reportsUnknownNamesAndValues() {
        val options = parse("-Xbinary=gcc=cms", "-Xbinary=gc=fast,smallBinary=maybe", "-Xbinary=auxGCThreads=-1")
        val expected = listOf(
            "unknown binary option 'gcc'",
            "unknown value 'fast' of binary option 'gc'",
            "unknown value 'maybe' of binary option 'smallBinary'",
            "unknown value '-1' of binary option 'auxGCThreads'",
        )
        assertEquals(expected, options.warnings)
        assertFalse(options.isSmall)
    }

    @Test
    fun smallProgramsAreOptimizedForSize() {
        val levels = listOf(listOf("-opt"), emptyList()).map { ProgramOptions.parse(Path.of("project"), it + "-Xbinary=smallBinary=true").level }
        assertEquals(listOf(OptimizationLevel.SIZE, OptimizationLevel.DEBUG), levels)
    }

    @Test
    fun linksTheLibrariesOfTheTarget() {
        val flags = "linkerKonanFlags.mingw_x64=/usr/lib/libstdc++.so.6 -Bdynamic -ldl --defsym __cxa_demangle=Konan_cxa_demangle --gc-sections"
        val options = parse("-Xoverride-konan-properties=$flags;linkerKonanFlags.linux_x64=-lother")
        assertEquals(listOf("/usr/lib/libstdc++.so.6", "-Bdynamic", "-ldl", "--gc-sections"), options.libraries)
        assertEquals(emptyList(), options.warnings)
    }

    private fun parse(vararg flags: String): TuningOptions = TuningOptions(flags.asList(), Target.WINDOWS_X64)
}
