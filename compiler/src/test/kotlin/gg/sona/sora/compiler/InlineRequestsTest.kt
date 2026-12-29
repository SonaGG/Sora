package gg.sona.sora.compiler

import gg.sona.sora.codegen.Target
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.FunctionFlag
import java.nio.file.Path
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class InlineRequestsTest {
    private val pool = KlibPool(InteropCache(InteropCache.defaultDirectory))
    private val klibs = listOf(
        Path.of(System.getProperty("sora.test.programs"), Target.WINDOWS_X64.klibName, "programs.klib"),
        Path.of(System.getProperty("sora.test.stdlib")),
    )

    @Test
    fun requestsReachTheBackend() {
        val program = lowering(checksCasts = false)
        val module = program.lower("requests/main")
        fun has(name: String, flag: FunctionFlag) = module.functions.first { it.name == "requests/$name" }.flags and flag.mask != 0
        for (name in listOf("large", "failing", "doubled.<get-doubled>", "Leaf.weight")) assertTrue(has(name, FunctionFlag.ALWAYS_INLINE), name)
        assertTrue(has("small", FunctionFlag.NO_INLINE))
        assertEquals(listOf("factorial", "waiting"), refused(program).filter { it in setOf("factorial", "waiting") })
        assertEquals(1, refused(program).count { it == "even" || it == "odd" })
    }

    @Test
    fun unoptimizedProgramsKeepTheirCalls() {
        val program = lowering(checksCasts = true)
        val module = program.lower("requests/main")
        assertEquals(0, module.functions.first { it.name == "requests/large" }.flags and FunctionFlag.ALWAYS_INLINE.mask)
        assertEquals(emptyList(), program.warnings)
    }

    private fun lowering(checksCasts: Boolean) = ProgramLowering(klibs.map { pool.open(it).library() }, checksCasts = checksCasts)

    private fun refused(program: ProgramLowering): List<String> = program.warnings.map { it.substringBefore(' ').substringAfter('/') }.sorted()
}
