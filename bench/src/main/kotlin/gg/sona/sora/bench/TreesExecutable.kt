package gg.sona.sora.bench

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.link.ProgramLinker
import gg.sona.sora.link.TreesProgram
import java.nio.file.Path
import kotlin.io.path.createParentDirectories

object TreesExecutable {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val codegen = NativeCodegen(Path.of(arguments[0]))
        val target = Target.valueOf(arguments[5])
        val linker = ProgramLinker.of(target, codegen, Path.of(arguments[1]), Path.of(arguments[2]))
        val program = TreesProgram(arguments[4].toLong()).build()
        val artifact = codegen.compile(program, CompileOptions(target, OptimizationLevel.RELEASE))
        linker.link(listOf(artifact), Path.of(arguments[3]).createParentDirectories())
    }
}
