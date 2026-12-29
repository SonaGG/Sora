package gg.sona.sora.codegen

import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class WideLoopsTest {
    private val codegen = NativeCodegen(Path.of(System.getProperty("sora.native.dir")))

    @Test
    fun vectorizedLoopsHaveWideVersions() {
        for (target in listOf(Target.WINDOWS_X64, Target.LINUX_X64)) {
            val ir = ir(target, VectorLevel.AVX512)
            assertContains(ir, "load i32, ptr @sora_vector_level")
            assertContains(ir, Regex("""define internal .*@"sum:avx2".*gc "sora""""))
            assertContains(ir, "<8 x i32>")
            assertContains(ir, "<16 x i32>")
        }
    }

    @Test
    fun levelLimitsTheVersions() {
        assertFalse(":avx512" in ir(Target.WINDOWS_X64, VectorLevel.AVX2))
        for (vectors in listOf(VectorLevel.BASELINE, VectorLevel.AVX)) assertHasNoVersions(ir(Target.WINDOWS_X64, vectors))
    }

    @Test
    fun shortLoopsHaveNoVersions() = assertHasNoVersions(ir(Target.WINDOWS_X64, VectorLevel.AVX512, count = 64))

    @Test
    fun otherTargetsHaveNoVersions() {
        for (target in listOf(Target.WINDOWS_ARM64, Target.LINUX_ARM64, Target.MACOS_ARM64, Target.MACOS_X64)) {
            assertHasNoVersions(ir(target, VectorLevel.AVX512))
        }
    }

    @Test
    fun smallerLevelsHaveNoVersions() {
        for (level in OptimizationLevel.entries) {
            val hasVersions = ":avx2" in ir(Target.WINDOWS_X64, VectorLevel.AVX2, level = level)
            assertEquals(level == OptimizationLevel.RELEASE || level == OptimizationLevel.AGGRESSIVE, hasVersions, "$level")
        }
    }

    private fun assertHasNoVersions(ir: String) {
        assertFalse(":avx" in ir)
        assertFalse("sora_vector_level" in ir)
    }

    private fun ir(target: Target, vectors: VectorLevel, count: Long? = null, level: OptimizationLevel = OptimizationLevel.RELEASE): String =
        codegen.compile(SampleModules.arraySum(count), CompileOptions(target, level, OutputKind.IR, vectors = vectors)).decodeToString()
}
