package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import java.nio.file.Path
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        if (arguments.size < 4) {
            System.err.println("Usage: sora <target> <output> <package/main> <klib>...")
            exitProcess(2)
        }
        val klibs = arguments.drop(3).map(Path::of)
        val target = Target.entries.first { it.klibName == arguments[0] }
        Compiler.fromSystemProperties().compile(klibs, arguments[2], Path.of(arguments[1]), target, OptimizationLevel.RELEASE)
    }
}
