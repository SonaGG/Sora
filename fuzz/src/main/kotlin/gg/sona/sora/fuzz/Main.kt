package gg.sona.sora.fuzz

import gg.sona.sora.conformance.ProcessorLimit
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        ProcessorLimit.apply(maxOf(1, Runtime.getRuntime().availableProcessors() / 2))
        val home = Path.of(System.getProperty("sora.fuzz.home"))
        val work = home.resolve("build/work").createDirectories()
        val isEqual = Toolchain(work, Path.of(System.getProperty("sora.kotlin.home"))).use { toolchain ->
            val options = arguments.filter { it.startsWith("--") }
            val (flags, files) = (arguments.toList() - options.toSet()).partition { it.startsWith("-") }
            val variants = flags.map { Variant.valueOf(it.removePrefix("-").uppercase()) }.ifEmpty { Variant.entries }
            if (files.isEmpty()) return@use Session(toolchain, work, SessionOptions.parse(options, variants)).use(Session::run)
            files.map { file ->
                println("== $file")
                Comparison(toolchain, work.resolve("comparison"), variants).compare(ProgramSources(Path.of(file)))
            }.all { it }
        }
        exitProcess(if (isEqual) 0 else 1)
    }
}
