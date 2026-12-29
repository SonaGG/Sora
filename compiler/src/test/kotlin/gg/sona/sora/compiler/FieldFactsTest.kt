package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.lower.ForeignAbi
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FieldFactsTest {
    @TempDir
    lateinit var directory: Path

    private val klibs = listOf(
        Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, "programs.klib"),
        Path.of(System.getProperty("sora.test.stdlib")),
    )
    private val module by lazy { lower(usesFieldFacts = true) }
    private val plain by lazy { lower(usesFieldFacts = false) }

    @Test
    fun callsOnFieldsWithOneClassAreDirect() {
        assertTrue(calls(plain, "fixed").any { it.startsWith("dispatch:") })
        assertTrue(calls(module, "fixed").single().startsWith("facts/Loud.sound"))
    }

    @Test
    fun callsOnElementsDependOnTheListTheyAreIn() {
        for ((name, target) in listOf("louder" to "facts/Loud.sound", "quieter" to "facts/Quiet.sound")) {
            assertTrue(calls(plain, name).any { it.startsWith("dispatch:facts/Voice.sound") })
            assertTrue(calls(module, name).none { it.startsWith("dispatch:facts/Voice.sound") })
            assertTrue(calls(module, name).any { it.startsWith(target) })
        }
    }

    @Test
    fun callsOnFieldsWithFewClassesCompareOnlyThose() {
        val name = calls(module, "chosen").single()
        assertTrue(name.startsWith("dispatch:"))
        val function = module.functions.first { it.name == "facts/chosen" }
        val callee = (0..<function.heads.size).last { function.op(it) == MirOp.CALL }.let { module.functions[function.first[it]] }
        val targets = (0..<callee.heads.size).filter { callee.op(it) == MirOp.CALL }.map { module.functions[callee.first[it]].name }
        assertEquals(setOf("facts/Loud.sound", "facts/Quiet.sound"), targets.toSet())
    }

    @Test
    fun answeredTypeTestsAndNullChecksDisappear() {
        assertTrue(calls(plain, "known").any { it.startsWith("is:") })
        assertEquals(emptyList(), calls(module, "known"))
        assertTrue(calls(module, "unknown").any { it.startsWith("is:") })
        assertTrue(count(plain, "present", MirOp.ICMP) > 0)
        assertEquals(0, count(module, "present", MirOp.ICMP))
        assertTrue(count(module, "absent", MirOp.ICMP) > 0)
    }

    @Test
    fun onlyFieldsWrittenDuringConstructionAreStable() {
        assertTrue(isStable(module, "size"))
        assertFalse(isStable(module, "changing"))
        assertFalse(isStable(plain, "size"))
    }

    @Test
    fun theOptionIsPartOfTheProgramKey() {
        val cache = ObjectCache(directory.resolve("cache"))
        val compiler = Compiler.fromSystemProperties(cache)
        val results = listOf(true, false, true, false).map { usesFieldFacts ->
            val output = directory.resolve("facts.exe")
            compiler.compile(klibs, "facts/main", output, Target.host, OptimizationLevel.RELEASE, usesFieldFacts = usesFieldFacts)
            output.readBytes()
        }
        assertFalse(results[0].contentEquals(results[1]))
        assertContentEquals(results[0], results[2])
        assertContentEquals(results[1], results[3])
        cache.finish()
    }

    private fun lower(usesFieldFacts: Boolean): MirModule {
        val pool = KlibPool(InteropCache(InteropCache.defaultDirectory))
        val program = ProgramLowering(klibs.map { pool.open(it).library() }, abi = ForeignAbi.WINDOWS_X64, usesFieldFacts = usesFieldFacts)
        return program.lower("facts/main")
    }

    private fun calls(module: MirModule, name: String): List<String> {
        val function = module.functions.first { it.name == "facts/$name" }
        return (0..<function.heads.size).filter { function.op(it) == MirOp.CALL }.map { module.functions[function.first[it]].name }.filter { "<get-" !in it }
    }

    private fun count(module: MirModule, name: String, op: MirOp): Int {
        val function = module.functions.first { it.name == "facts/$name" }
        return (0..<function.heads.size).count { function.op(it) == op }
    }

    private fun isStable(module: MirModule, name: String): Boolean {
        val function = module.functions.first { it.name == "facts/Speaker.$name.<get-$name>" }
        return (0..<function.heads.size).any { function.op(it) == MirOp.LOAD && function.third[it] != 0 }
    }
}
