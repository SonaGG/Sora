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
    ) {
        val opened = ArrayList<Klib>()
        try {
            klibs.mapTo(opened, Klib::open)
            val libraries = opened.map { Library(it, it.ir ?: interop.component(it)) }
            val module = ProgramLowering(libraries, collectsAlways).lower(entry, libraries.filterIndexed { index, _ -> klibs[index] in tested })
            linker.link(listOf(codegen.compile(module, CompileOptions(Target.WINDOWS_X64, level))), output)
        } finally {
            opened.forEach(Klib::close)
        }
    }

    companion object {
        fun fromSystemProperties(): Compiler {
            val codegen = NativeCodegen(directory("sora.native.dir"))
            return Compiler(codegen, WindowsLinker(codegen, directory("sora.runtime.dir"), directory("sora.sysroot")))
        }

        private fun directory(property: String): Path =
            Path.of(requireNotNull(System.getProperty(property)) { "System property $property is not set" })
    }
}
