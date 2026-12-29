package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.codegen.VectorLevel
import java.nio.file.Path
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        if ("--version" in arguments) return println("Sora ${SoraVersion.name}")
        val (flags, values) = arguments.partition { it.startsWith("-") }
        if (values.size < 3) {
            System.err.println("Usage: sora --version | sora [-g] [-debug] [-stress] [-no-field-facts] [-shared] [-objects] [-target=<name>] [-vectors=<level>] [-processor-limit=<level>] <output> <package/main> <klib>...")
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
        val report = compiler.compile(
            klibs, values[1], Path.of(values[0]), target, level,
            collectsAlways = "-stress" in flags, debuggable = "-g" in flags, vectors = vectors, processorLimit = limit,
            usesFieldFacts = "-no-field-facts" !in flags,
            exporting = if ("-shared" in flags) setOf(klibs.first()) else emptySet(),
        )
        report.warnings.forEach { System.err.println("warning: $it") }
        cache?.finish()
    }

    private fun vectorLevel(flags: List<String>, option: String): VectorLevel? =
        flags.firstOrNull { it.startsWith(option) }?.let { VectorLevel.valueOf(it.removePrefix(option).uppercase()) }

    private const val TARGET = "-target="
    private const val VECTORS = "-vectors="
    private const val PROCESSOR_LIMIT = "-processor-limit="
}
