package gg.sona.sora.bench

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.UnitPacker
import gg.sona.sora.codegen.UnitPlan
import gg.sona.sora.klib.Klib
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.ProgramLowering
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.nio.file.Path

object EditAnalysis {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val level = OptimizationLevel.valueOf(arguments[0])
        val (standardLibrary, original) = arguments.drop(1).map(Path::of)
        Arena.ofShared().use { arena ->
            val before = pack(level, original, standardLibrary, arena)
            println("$original: ${before.size} units")
            for (edited in arguments.drop(3).map(Path::of)) {
                val after = pack(level, edited, standardLibrary, arena)
                val changed = after.filter { (name, content) -> before[name]?.mismatch(content) != -1L }.keys
                println("$edited: ${changed.size} of ${after.size} units changed: ${changed.joinToString()}")
            }
        }
    }

    private fun pack(level: OptimizationLevel, program: Path, standardLibrary: Path, arena: Arena): Map<String, MemorySegment> {
        val libraries = listOf(program, standardLibrary).map { Library(Klib.load(it)) }
        val module = ProgramLowering(libraries, checksCasts = level == OptimizationLevel.DEBUG, delaysFrames = level != OptimizationLevel.DEBUG).lower("app/main")
        val plan = if (level == OptimizationLevel.DEBUG) UnitPlan.split(module) else UnitPlan.optimized(module)
        val packer = UnitPacker(plan)
        return plan.units.associate { it.name to packer.pack(it, arena) }
    }
}
