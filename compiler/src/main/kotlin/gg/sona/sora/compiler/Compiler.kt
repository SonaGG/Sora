package gg.sona.sora.compiler

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.klib.Klib
import gg.sona.sora.link.WindowsLinker
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.ProgramLowering
import java.nio.file.Path

class Compiler(
    private val codegen: NativeCodegen,
    private val linker: WindowsLinker,
    interopDirectory: Path = InteropCache.defaultDirectory,
) {
    private val interop = InteropCache(interopDirectory)

    fun compile(
        klibs: List<Path>,
        entry: String,
        output: Path,
        level: OptimizationLevel,
        collectsAlways: Boolean = false,
        tested: Set<Path> = emptySet(),
        linkerOptions: List<String> = emptyList(),
        checksAssertions: Boolean = false,
        debuggable: Boolean = false,
    ) {
        val opened = ArrayList<Klib>()
        try {
            klibs.mapTo(opened, Klib::open)
            val libraries = opened.map { Library(it, it.ir ?: interop.component(it)) }
            val program = ProgramLowering(libraries, collectsAlways, level == OptimizationLevel.DEBUG, checksAssertions)
            val module = program.lower(entry, libraries.filterIndexed { index, _ -> klibs[index] in tested })
            val foreign = program.foreignLibraries
            val artifact = codegen.compile(module, CompileOptions(Target.WINDOWS_X64, level, debuggable = debuggable), foreign.flatMap { it.stubs(TARGET) })
            RuntimeSymbolCheck.guard(module) {
                linker.link(listOf(artifact), output, foreign.flatMap { it.included(TARGET) }, foreign.flatMap(Library::linkerOptions) + linkerOptions, debuggable)
            }
        } finally {
            opened.forEach(Klib::close)
        }
    }

    companion object {
        private const val TARGET = "mingw_x64"

        fun fromSystemProperties(): Compiler {
            val codegen = NativeCodegen(directory("sora.native.dir"))
            return Compiler(codegen, WindowsLinker(codegen, directory("sora.runtime.dir"), directory("sora.sysroot")))
        }

        private fun directory(property: String): Path =
            Path.of(requireNotNull(System.getProperty(property)) { "System property $property is not set" })
    }
}
