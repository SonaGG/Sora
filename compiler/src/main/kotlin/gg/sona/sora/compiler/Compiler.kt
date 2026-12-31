package gg.sona.sora.compiler

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.codegen.UnitPlan
import gg.sona.sora.codegen.VectorLevel
import gg.sona.sora.interop.InteropCache
import gg.sona.sora.link.ProgramLinker
import gg.sona.sora.lower.ForeignAbi
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.survey.AllocationSurvey
import java.lang.foreign.MemorySegment
import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.name
import kotlin.io.path.readBytes

class Compiler(
    private val codegen: NativeCodegen,
    private val linkers: (Target) -> ProgramLinker,
    interopDirectory: Path = InteropCache.defaultDirectory,
    cache: ObjectCache? = null,
    private val smallestSplit: Long = UnitPlan.SMALLEST_SPLIT,
    private val largestUnit: Int = UnitPlan.LARGEST_UNIT,
) {
    private val klibPool = KlibPool(InteropCache(interopDirectory))
    private val units = UnitCompiler(codegen, cache)
    private val programs = cache?.let(::ProgramCache)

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
        checksCasts: Boolean = level == OptimizationLevel.DEBUG,
        vectors: VectorLevel = VectorLevel.AVX2,
        processorLimit: VectorLevel? = null,
        usesFieldFacts: Boolean = level != OptimizationLevel.DEBUG,
        cpu: String = target.baselineCpu,
        features: String = "",
        exporting: Set<Path> = emptySet(),
        survey: AllocationSurvey? = null,
        collects: Boolean = true,
        binaries: List<Path> = emptyList(),
    ): BuildReport {
        val report = BuildReport()
        val linker = linkers(target)
        val isCollected = collects || level == OptimizationLevel.DEBUG
        if (!collects && isCollected) report.warnings += "gc=noop removes the collector only from optimized programs"
        val options = CompileOptions(target, level, cpu = cpu, features = features, debuggable = debuggable, vectors = vectors, shared = exporting.isNotEmpty(), collects = isCollected)
        val opened = report.measure(BuildPhase.LOAD) { klibs.map(klibPool::open) }
        val isTested = klibs.map(tested::contains)
        val isExported = klibs.map(exporting::contains)
        val key = if (programs == null || survey != null || !ProgramCache.accepts(linkerOptions)) null else report.measure(BuildPhase.LOAD) {
            val flags = "$entry\n$options\n$smallestSplit $largestUnit $collectsAlways $checksCasts $checksAssertions $processorLimit $usesFieldFacts\n$linkerOptions\n$isTested\n$isExported\n${linker.toolchain}\n${binaries.map(Path::name)}"
            val key = ContentKey("program").add(CompilerIdentity.digest).add(codegen.identity).add(flags).add(linker.runtime(isCollected))
            opened.forEach { key.add(it.digest) }
            binaries.forEach(key::add)
            key.finish()
        }
        if (key != null && report.measure(BuildPhase.LINK) { checkNotNull(programs).restore(key, if (exporting.isEmpty()) listOf(output) else listOf(output, ExportHeader.of(output))) }) return report
        val libraries = opened.map(OpenKlib::library)
        val program = ProgramLowering(libraries, collectsAlways, checksCasts, checksAssertions, abi(target), processorLimit?.ordinal, usesFieldFacts, level != OptimizationLevel.DEBUG, survey, isCollected, Workers)
        val module = report.measure(BuildPhase.LOWER) { program.lower(entry, libraries.filterIndexed { index, _ -> isTested[index] }, libraries.filterIndexed { index, _ -> isExported[index] }) }
        report.warnings += program.warnings
        val foreign = program.foreignLibraries
        val name = target.klibName
        val plan = report.measure(BuildPhase.PARTITION) { if (!isCollected) UnitPlan.single(module) else if (level == OptimizationLevel.DEBUG) UnitPlan.split(module) else UnitPlan.optimized(module, smallestSplit, largestUnit) }
        val objects = AllocationFailures.guard(program.allocations) {
            report.measure(BuildPhase.COMPILE) { units.compile(plan, options, foreign.flatMap { it.stubs(name) }, report) }
        }
        val linked = libraries.filter { !it.isPlatform || it in foreign }
        val (sources, machineCode) = binaries.partition { it.extension == "bc" }
        val compiled = report.measure(BuildPhase.COMPILE) { units.compileSources(sources.map(::content) + foreign.flatMap { it.compiledSources(name) } + linked.flatMap { it.includedBitcode(name) }, options) }
        val foreignOptions = linked.flatMap { it.linkerOptions(name) }
        RuntimeSymbolCheck.guard(module) {
            report.measure(BuildPhase.LINK) {
                linker.link(objects, output, machineCode.map(::content) + compiled + linked.flatMap { it.included(name) }, foreignOptions + program.linkerOptions + linkerOptions, debuggable, program.exports.map { it.name }, isCollected)
            }
        }
        val header = if (exporting.isEmpty()) null else ExportHeader.write(output, program.exports)
        if (key != null && ProgramCache.accepts(foreignOptions)) checkNotNull(programs).store(key, listOfNotNull(output, header))
        return report
    }

    private fun content(file: Path): MemorySegment = MemorySegment.ofArray(file.readBytes())

    private fun abi(target: Target): ForeignAbi = when (target) {
        Target.WINDOWS_X64 -> ForeignAbi.WINDOWS_X64
        Target.LINUX_X64, Target.MACOS_X64 -> ForeignAbi.SYSTEM_V_X64
        Target.LINUX_ARM64, Target.WINDOWS_ARM64 -> ForeignAbi.PROCEDURE_CALL_ARM64
        Target.MACOS_ARM64 -> ForeignAbi.APPLE_ARM64
    }

    companion object {
        fun fromSystemProperties(
            cache: ObjectCache? = null,
            smallestSplit: Long = UnitPlan.SMALLEST_SPLIT,
            largestUnit: Int = UnitPlan.LARGEST_UNIT,
            writesObjects: Boolean = false,
        ): Compiler {
            val codegen = NativeCodegen(directory("sora.native.dir"))
            val runtime = directory("sora.runtime.dir")
            val dependencies = directory("sora.dependencies")
            val linkers = { target: Target ->
                if (writesObjects) ProgramLinker.writingObjects(target, codegen, runtime) else ProgramLinker.of(target, codegen, runtime, dependencies)
            }
            return Compiler(codegen, linkers, cache = cache, smallestSplit = smallestSplit, largestUnit = largestUnit)
        }

        private fun directory(property: String): Path =
            Path.of(requireNotNull(System.getProperty(property)) { "System property $property is not set" })
    }
}
