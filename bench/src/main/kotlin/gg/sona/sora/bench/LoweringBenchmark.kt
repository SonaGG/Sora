package gg.sona.sora.bench

import gg.sona.sora.interop.InteropCache
import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.Klib
import gg.sona.sora.klib.KlibIndex
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.LibraryEntries
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.MirModule
import java.lang.management.ManagementFactory
import java.nio.file.Files
import java.nio.file.Path

object LoweringBenchmark {
    private const val MEGABYTE = 1 shl 20

    @JvmStatic
    fun main(arguments: Array<String>) {
        val (rounds, level, entry, list) = arguments
        val interop = InteropCache(InteropCache.defaultDirectory)
        val klibs = Files.readAllLines(Path.of(list)).filter(String::isNotBlank).map { Klib.load(Path.of(it.trim())) }
        val components = klibs.map { it.ir ?: interop.component(it) }
        repeat(rounds.toInt()) { round ->
            val start = System.nanoTime()
            val indexes = components.map { component -> lazy { component?.let(KlibIndex::build) } }
            val entries = components.map { component -> lazy { LibraryEntries.of(component) } }
            val loaded = System.nanoTime()
            val cpu = ManagementFactory.getThreadMXBean().currentThreadCpuTime
            val module = lower(klibs, components, indexes, entries, level, entry)
            val finished = System.nanoTime()
            val used = (ManagementFactory.getThreadMXBean().currentThreadCpuTime - cpu) / 1_000_000
            val live = liveMegabytes()
            println(
                "round $round: lower ${(finished - loaded) / 1_000_000} ms, $used ms of thread time, load ${(loaded - start) / 1_000_000} ms, " +
                    "live $live MB, ${module.functions.size} functions, ${module.functions.sumOf { it.heads.size.toLong() }} instructions, digest ${ModuleDigest.of(module)}",
            )
        }
    }

    private fun lower(
        klibs: List<Klib>,
        components: List<IrComponent?>,
        indexes: List<Lazy<KlibIndex?>>,
        entries: List<Lazy<LibraryEntries>>,
        level: String,
        entry: String,
    ): MirModule {
        val libraries = klibs.indices.map { Library(klibs[it], components[it], { entries[it].value }) { indexes[it].value } }
        return ProgramLowering(libraries, checksCasts = level == "DEBUG", delaysFrames = level != "DEBUG").lower(entry)
    }

    private fun liveMegabytes(): Long {
        System.gc()
        return ManagementFactory.getMemoryMXBean().heapMemoryUsage.used / MEGABYTE
    }
}
