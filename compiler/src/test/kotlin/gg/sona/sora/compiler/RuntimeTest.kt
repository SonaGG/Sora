package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.link.ProgramHost
import org.junit.jupiter.api.Timeout
import kotlin.test.Test
import kotlin.test.assertEquals

abstract class RuntimeTest(host: ProgramHost, private val newerCpu: String) : ProgramTest(host) {
    @Test
    fun simd() = checkRecorded("simd")

    @Test
    fun blobs() = checkRecorded("blobs")

    @Test
    fun flattening() = checkRecorded("flat")

    @Test
    fun pairsOutliveCollections() = checkRecorded("pairs")

    @Test
    fun flatFieldsAreNotTorn() = check("tearing", "torn 0", levels = listOf(OptimizationLevel.RELEASE))

    @Test
    fun bitFields() = checkRecorded("bitfields")

    @Test
    fun cleanups() = checkRecorded("cleanups")

    @Test
    fun nativeOwnersOutliveCalls() = checkRecorded("holding")

    @Test
    fun collector() = checkRecorded("collector", NORMAL)

    @Test
    fun collectsWhileOutputIsBlocked() = checkRecorded("output", NORMAL)

    @Test
    fun presentValuesIgnoreTheirReplacement() = checkRecorded("elvis")

    @Test
    fun valueClassesStartTheirCompanions() = checkRecorded("companions")

    @Test
    fun delegatedPropertiesHoldLocalClasses() = checkRecorded("delegates")

    @Test
    fun localTypesAppearInEnclosingSignatures() = checkRecorded("contexts")

    @Test
    fun variablesOfDifferentPathsMeet() = checkRecorded("paths")

    @Test
    @Timeout(180, threadMode = Timeout.ThreadMode.SEPARATE_THREAD)
    fun longListsCompileQuickly() = checkRecorded("literals")

    @Test
    fun programsForNewerProcessors() {
        for (name in listOf("numbers", "arrays", "exceptions", "coroutines", "simd")) {
            val executable = host.executable(directory, "newer-$name")
            compiler.compile(klibs, "$name/main", executable, host.target, OptimizationLevel.RELEASE, collectsAlways = true, cpu = newerCpu)
            assertEquals(lines(recorded(name)), host.run(executable).output, name)
        }
    }
}
