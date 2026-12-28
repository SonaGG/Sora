package gg.sona.sora.server

import gg.sona.sora.compiler.Compiler
import java.nio.file.Path

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val (state, home) = arguments.map(Path::of)
        val standardLibrary = home.resolve("klib/common/stdlib")
        Server(state, CompileCommand(Compiler.fromSystemProperties(), standardLibrary)).run()
    }
}
