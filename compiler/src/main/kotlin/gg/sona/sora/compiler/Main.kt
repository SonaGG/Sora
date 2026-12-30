package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.codegen.VectorLevel
import gg.sona.sora.lower.RejectedProgramException
import gg.sona.sora.lower.survey.AllocationSurvey
import java.nio.file.Path
import kotlin.io.path.writeLines
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        if ("--version" in arguments) return println("Sora ${SoraVersion.name}")
        val (flags, values) = arguments.partition { it.startsWith("-") }
        if (values.size < 3) {
            System.err.println("Usage: sora --version | sora [-g] [-debug] [-stress] [-no-field-facts] [-gc=noop] [-shared] [-objects] [-survey[=callers]] [-target=<name>] [-vectors=<level>] [-processor-limit=<level>] <output> <package/main> <klib>...")
            exitProcess(2)
        }
        val klibs = values.drop(2).map(Path::of)
        val name = flags.firstOrNull { it.startsWith(TARGET) }?.removePrefix(TARGET) ?: Target.host.klibName
        val target = Target.ofKlib(name)
        val level = if ("-debug" in flags) OptimizationLevel.DEBUG else OptimizationLevel.RELEASE
        val vectors = vectorLevel(flags, VECTORS) ?: VectorLevel.AVX2
        val limit = vectorLevel(flags, PROCESSOR_LIMIT)
        val writesObjects = "-objects" in flags
        val cache = if (writesObjects) null else ObjectCache()
        val compiler = Compiler.fromSystemProperties(cache, writesObjects = writesObjects)
        val survey = flags.firstOrNull { it.startsWith(SURVEY) }?.let { AllocationSurvey(separatesCallers = it == "$SURVEY=callers") }
        val report = try {
            compiler.compile(
                klibs, values[1], Path.of(values[0]), target, level,
                collectsAlways = "-stress" in flags, debuggable = "-g" in flags, vectors = vectors, processorLimit = limit,
                usesFieldFacts = "-no-field-facts" !in flags,
                exporting = if ("-shared" in flags) setOf(klibs.first()) else emptySet(),
                survey = survey,
                collects = "-gc=noop" !in flags,
            )
        } catch (failure: RejectedProgramException) {
            System.err.println("error: ${failure.message}")
            exitProcess(1)
        }
        report.warnings.forEach { System.err.println("warning: $it") }
        cache?.finish()
        if (survey != null) Path.of("${values[0]}.sites").writeLines(survey.lines + report.nanoseconds.map { (phase, time) -> "build\t$phase\t${time / 1_000_000}" })
    }

    private fun vectorLevel(flags: List<String>, option: String): VectorLevel? =
        flags.firstOrNull { it.startsWith(option) }?.let { VectorLevel.valueOf(it.removePrefix(option).uppercase()) }

    private const val SURVEY = "-survey"
    private const val TARGET = "-target="
    private const val VECTORS = "-vectors="
    private const val PROCESSOR_LIMIT = "-processor-limit="
}
