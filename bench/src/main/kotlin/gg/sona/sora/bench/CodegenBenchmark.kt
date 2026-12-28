package gg.sona.sora.bench

import gg.sona.sora.codegen.CompileOptions
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.OutputKind
import gg.sona.sora.codegen.Target
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.system.measureNanoTime

object CodegenBenchmark {
    private const val FUNCTIONS = 1000
    private val codegen = NativeCodegen(Path.of(System.getProperty("sora.native.dir")))

    @JvmStatic
    fun main(arguments: Array<String>) {
        val module = SyntheticModule.create(FUNCTIONS)
        val options = CompileOptions(Target.WINDOWS_X64, OptimizationLevel.RELEASE)
        val bitcodeOptions = options.copy(output = OutputKind.BITCODE)
        val bitcode = codegen.compile(module, bitcodeOptions)
        val fromPacked = median(30) { codegen.compile(module, bitcodeOptions) }
        val fromBitcode = median(30) { codegen.compileBitcode(bitcode, bitcodeOptions) }
        println("packed buffer to bitcode: %.2f ms".format(fromPacked))
        println("bitcode to bitcode:       %.2f ms".format(fromBitcode))
        for (level in listOf(OptimizationLevel.DEBUG, OptimizationLevel.RELEASE)) {
            println("$level object:            %.1f ms".format(median(5) { codegen.compile(module, options.copy(level = level)) }))
        }
        for (threads in listOf(1, 2, 4, 8, 16)) printScaling(threads, options)
    }

    private fun printScaling(threads: Int, options: CompileOptions) {
        val unit = SyntheticModule.create(FUNCTIONS / 4)
        val jobs = List(threads * 4) { Callable { codegen.compile(unit, options) } }
        Executors.newFixedThreadPool(threads).use { pool ->
            val seconds = measureNanoTime { pool.invokeAll(jobs).forEach { it.get() } } / 1e9
            println("%2d threads: %.0f functions/s".format(threads, jobs.size * FUNCTIONS / 4 / seconds))
        }
    }

    private fun median(runs: Int, action: () -> Unit): Double {
        action()
        return List(runs) { measureNanoTime(action) }.sorted()[runs / 2] / 1e6
    }
}
