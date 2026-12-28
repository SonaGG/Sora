package gg.sona.sora.server

import gg.sona.sora.compiler.Compiler
import gg.sona.sora.compiler.ObjectCache
import java.nio.file.Path

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val (state, home) = arguments.map(Path::of)
        val standardLibrary = home.resolve("klib/common/stdlib")
        Server(state, CompileCommand(Compiler.fromSystemProperties(ObjectCache()), standardLibrary)).run()
    }
}
