package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import java.nio.file.Path
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val (flags, values) = arguments.partition { it.startsWith("-") }
        if (values.size < 3) {
            System.err.println("Usage: sora [-g] [-debug] [-stress] [-target=<name>] <output> <package/main> <klib>...")
            exitProcess(2)
        }
        val klibs = values.drop(2).map(Path::of)
        val name = flags.firstOrNull { it.startsWith(TARGET) }?.removePrefix(TARGET) ?: Target.WINDOWS_X64.klibName
        val target = Target.entries.first { it.klibName == name }
        val level = if ("-debug" in flags) OptimizationLevel.DEBUG else OptimizationLevel.RELEASE
        val cache = ObjectCache()
        val compiler = Compiler.fromSystemProperties(cache)
        compiler.compile(klibs, values[1], Path.of(values[0]), target, level, collectsAlways = "-stress" in flags, debuggable = "-g" in flags)
        cache.finish()
    }

    private const val TARGET = "-target="
}
