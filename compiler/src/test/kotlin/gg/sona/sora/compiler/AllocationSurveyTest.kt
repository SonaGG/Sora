package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.lower.survey.AllocationSurvey
import org.junit.jupiter.api.io.CleanupMode
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.readLines
import kotlin.io.path.readText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AllocationSurveyTest {
    @TempDir(cleanup = CleanupMode.NEVER)
    lateinit var directory: Path

    private val klibs = listOf("library.klib", "programs.klib").map { Path.of(System.getProperty("sora.test.programs"), Target.host.klibName, it) }
        .plusElement(Path.of(System.getProperty("sora.test.stdlib")))

    @Test
    fun placementsAndCounts() {
        for (split in listOf(null, 0L)) {
            val sites = survey(separatesCallers = false, split)
            assertEquals(listOf(CONFINED), sites.getValue("survey/Cell survey/confined"))
            assertEquals(listOf("false true false 5 2000"), sites.getValue("survey/Cell survey/make"))
            assertEquals(listOf("false false false 4 1000"), sites.getValue("survey/Shared survey/keep"))
            assertEquals(listOf("false false false 2 1000"), sites.getValue("survey/Node survey/push"))
            assertEquals(listOf("true false false 1 0"), sites.getValue("survey/Point survey/removed"))
        }
    }

    @Test
    fun separatedCallers() {
        val sites = survey(separatesCallers = true, null)
        val made = sites.filterKeys { it.startsWith("survey/Cell survey/make") }.values.flatten().sorted()
        assertEquals(listOf("false true false 1 1000", "false true false 4 1000"), made)
    }

    @Test
    fun identity() {
        val survey = AllocationSurvey()
        compile(survey, null)
        val identities = survey.lines.map { it.split('\t') }.filter { it.first() == "site" }.associate { it[TYPE] to it[IDENTITY].toBoolean() }
        assertEquals(true, identities["survey/Marker"])
        assertEquals(false, identities["survey/Point"])
        assertEquals(false, identities["survey/Shared"])
    }

    private fun survey(separatesCallers: Boolean, split: Long?): Map<String, List<String>> {
        val survey = AllocationSurvey(separatesCallers)
        val executable = compile(survey, split)
        val errors = directory.resolve("errors.txt")
        val process = ProcessBuilder(executable.toString()).redirectOutput(directory.resolve("output.txt").toFile()).redirectError(errors.toFile()).start()
        assertEquals(0, process.waitFor(), errors.readText())
        assertEquals(listOf("2498501", "1998"), directory.resolve("output.txt").readLines())
        val counts = errors.readLines().map { it.split('\t') }.filter { it.first() == "count" }.associate { it[1] to it[COUNT] }
        assertTrue(errors.readLines().first().startsWith("allocated\t"))
        return survey.lines.map { it.split('\t') }.filter { it.first() == "site" }.groupBy(
            { "${it[TYPE]} ${it[FUNCTION]}" },
            { row -> (row.subList(2, KIND) + (counts[row[1]] ?: "0")).joinToString(" ") },
        )
    }

    private fun compile(survey: AllocationSurvey, split: Long?): Path {
        val compiler = if (split == null) Compiler.fromSystemProperties() else Compiler.fromSystemProperties(smallestSplit = split)
        val executable = directory.resolve("survey-$split.exe")
        compiler.compile(klibs, "survey/main", executable, Target.host, OptimizationLevel.RELEASE, survey = survey)
        return executable
    }

    private companion object {
        const val CONFINED = "true false false 1 1000"
        const val COUNT = 2
        const val KIND = 6
        const val TYPE = 7
        const val IDENTITY = 10
        const val FUNCTION = 14
    }
}
