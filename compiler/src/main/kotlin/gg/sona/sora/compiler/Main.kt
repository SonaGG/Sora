package gg.sona.sora.compiler

import gg.sona.sora.codegen.OptimizationLevel
import java.nio.file.Path
import kotlin.system.exitProcess

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        if (arguments.size < 3) {
            System.err.println("Usage: sora <output> <package/main> <klib>...")
            exitProcess(2)
        }
        val klibs = arguments.drop(2).map(Path::of)
        Compiler.fromSystemProperties().compile(klibs, arguments[1], Path.of(arguments[0]), OptimizationLevel.RELEASE)
    }
}
