package gg.sona.sora.compiler

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.codegen.UnitPlan
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.klib.Klib
import gg.sona.sora.link.ProgramLinker
import gg.sona.sora.lower.ForeignAbi
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.ProgramLowering
import java.nio.file.Path

class Compiler(
    private val codegen: NativeCodegen,
    private val linkers: (Target) -> ProgramLinker,
    interopDirectory: Path = InteropCache.defaultDirectory,
    cache: ObjectCache? = null,
) {
    private val interop = InteropCache(interopDirectory)
    private val units = UnitCompiler(codegen, cache)

    fun compile(
        klibs: List<Path>,
        entry: String,
        output: Path,
        target: Target,
        level: OptimizationLevel,
        collectsAlways: Boolean = false,
        tested: Set<Path> = emptySet(),
        linkerOptions: List<String> = emptyList(),
        checksAssertions: Boolean = false,
        debuggable: Boolean = false,
    ): BuildReport {
        val report = BuildReport()
        val linker = linkers(target)
        val opened = ArrayList<Klib>()
        try {
            val libraries = report.measure(BuildPhase.LOAD) {
                klibs.mapTo(opened, Klib::open)
                opened.map { Library(it, it.ir ?: interop.component(it)) }
            }
            val program = ProgramLowering(libraries, collectsAlways, level == OptimizationLevel.DEBUG, checksAssertions, abi(target))
            val module = report.measure(BuildPhase.LOWER) { program.lower(entry, libraries.filterIndexed { index, _ -> klibs[index] in tested }) }
            val foreign = program.foreignLibraries
            val name = target.klibName
            val plan = report.measure(BuildPhase.PARTITION) { if (level == OptimizationLevel.DEBUG) UnitPlan.split(module) else UnitPlan.single(module) }
            val objects = report.measure(BuildPhase.COMPILE) {
                units.compile(plan, CompileOptions(target, level, debuggable = debuggable), foreign.flatMap { it.stubs(name) }, report)
            }
            RuntimeSymbolCheck.guard(module) {
                report.measure(BuildPhase.LINK) {
                    linker.link(objects, output, foreign.flatMap { it.included(name) }, foreign.flatMap { it.linkerOptions(name) } + linkerOptions, debuggable)
                }
            }
        } finally {
            opened.forEach(Klib::close)
        }
        return report
    }

    private fun abi(target: Target): ForeignAbi = if (target == Target.WINDOWS_X64) ForeignAbi.WINDOWS_X64 else ForeignAbi.SYSTEM_V_X64

    companion object {
        fun fromSystemProperties(cache: ObjectCache? = null): Compiler {
            val codegen = NativeCodegen(directory("sora.native.dir"))
            val runtime = directory("sora.runtime.dir")
            val dependencies = directory("sora.dependencies")
            return Compiler(codegen, { ProgramLinker.of(it, codegen, runtime, dependencies) }, cache = cache)
        }

        private fun directory(property: String): Path =
            Path.of(requireNotNull(System.getProperty(property)) { "System property $property is not set" })
    }
}
