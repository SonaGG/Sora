package gg.sona.sora.compiler

import gg.sona.sora.codegen.CodegenUnit
import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.UnitPacker
import gg.sona.sora.codegen.UnitPlan
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout
import java.util.concurrent.ConcurrentLinkedQueue

internal class UnitCompiler(private val codegen: NativeCodegen, private val cache: ObjectCache?) {
    fun compile(plan: UnitPlan, options: CompileOptions, libraries: List<MemorySegment>, report: BuildReport): List<ByteArray> {
        val packers = ConcurrentLinkedQueue<UnitPacker>()
        return Workers.map(plan.units, CodegenUnit::weight) { unit ->
            val packer = packers.poll() ?: UnitPacker(plan)
            Arena.ofConfined().use { arena ->
                val input = packer.pack(unit, arena)
                packers.add(packer)
                compile(unit, input, options, if (unit.usesForeignCode) libraries else emptyList(), report)
            }
        }
    }

    fun compileSources(sources: List<MemorySegment>, options: CompileOptions): List<MemorySegment> =
        Workers.map(sources, MemorySegment::byteSize) { MemorySegment.ofArray(compileSource(it, options)) }

    private fun compileSource(source: MemorySegment, options: CompileOptions): ByteArray {
        val produce = { codegen.compileBitcode(source.toArray(ValueLayout.JAVA_BYTE), options) }
        if (cache == null) return produce()
        return cache.obtain(ContentKey("source").add(codegen.identity).add(options.toString()).add(source).finish(), produce)
    }

    private fun compile(
        unit: CodegenUnit,
        input: MemorySegment,
        options: CompileOptions,
        libraries: List<MemorySegment>,
        report: BuildReport,
    ): ByteArray {
        val produce = {
            report.compiled(unit.name)
            codegen.compile(input, options, libraries)
        }
        if (cache == null) return produce()
        val key = ContentKey("object").add(codegen.identity).add(options.toString()).add(input)
        libraries.forEach(key::add)
        return cache.obtain(key.finish(), produce)
    }
}
