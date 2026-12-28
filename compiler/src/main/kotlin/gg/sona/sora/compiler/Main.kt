package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import java.nio.file.Path
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val (flags, values) = arguments.partition { it.startsWith("-") }
        if (values.size < 3) {
            System.err.println("Usage: sora [-g] [-debug] <output> <package/main> <klib>...")
            exitProcess(2)
        }
        val klibs = values.drop(2).map(Path::of)
        val level = if ("-debug" in flags) OptimizationLevel.DEBUG else OptimizationLevel.RELEASE
        Compiler.fromSystemProperties().compile(klibs, values[1], Path.of(values[0]), level, debuggable = "-g" in flags)
    }
}
