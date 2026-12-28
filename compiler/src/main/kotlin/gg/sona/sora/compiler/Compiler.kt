package gg.sona.sora.compiler

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.klib.Klib
import gg.sona.sora.link.WindowsLinker
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.ProgramLowering
import java.nio.file.Path

class Compiler(private val codegen: NativeCodegen, private val linker: WindowsLinker) {
    fun compile(
        klibs: List<Path>,
        entry: String,
        output: Path,
        level: OptimizationLevel,
        collectsAlways: Boolean = false,
        checksAssertions: Boolean = false,
    ) {
        val opened = ArrayList<Klib>()
        try {
            klibs.mapTo(opened, Klib::open)
            val module = ProgramLowering(opened.map(::Library), collectsAlways, level == OptimizationLevel.DEBUG, checksAssertions).lower(entry)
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
