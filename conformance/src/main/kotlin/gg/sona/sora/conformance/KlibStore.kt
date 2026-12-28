package gg.sona.sora.conformance

import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.createFile
import kotlin.io.path.deleteIfExists
import kotlin.io.path.exists
import kotlin.io.path.readText
import kotlin.io.path.writeText

class KlibStore(private val directory: Path, private val compiler: StockCompiler, private val compilerVersion: String, private val format: OlderFormat?) {
    fun produce(job: KlibJob): KlibResult {
        val target = directory.resolve(job.key(listOfNotNull(compilerVersion, format?.version).joinToString("-klib-")))
        if (!target.resolve(FINISHED).exists()) {
            target.createDirectories()
            target.resolve(FAILURE).deleteIfExists()
            build(job, target)
            target.resolve(FINISHED).createFile()
        }
        val failure = target.resolve(FAILURE).takeIf(Path::exists)?.readText()
        return KlibResult(if (failure == null) job.units.indices.map { klib(target, it) } else emptyList(), failure)
    }

    private fun build(job: KlibJob, output: Path) {
        val sourceDirectory = output.resolve("src")
        job.units.forEachIndexed { index, unit ->
            val failure = compiler.compile(arguments(job, unit, sourceDirectory, output, index))
            if (failure != null) {
                output.resolve(FAILURE).writeText(failure)
                return
            }
        }
    }

    private fun arguments(job: KlibJob, unit: KlibUnit, sourceDirectory: Path, output: Path, index: Int): List<String> = buildList {
        addAll(listOf("-p", "library", "-nowarn", "-no-default-libs", "-module-name", unit.name, "-o", klib(output, index).toString()))
        addAll(job.arguments)
        format?.let { addAll(it.arguments) }
        unit.dependencies.forEach { addAll(listOf("-l", klib(output, it).toString())) }
        if (unit.friends.isNotEmpty()) add("-friend-modules=${unit.friends.joinToString(";") { klib(output, it).toString() }}")
        val isFragmented = unit.fragments.size > 1
        if (isFragmented) add("-Xfragments=${unit.fragments.joinToString(",", transform = KlibFragment::name)}")
        for (fragment in unit.fragments) {
            fragment.refines.forEach { add("-Xfragment-refines=${fragment.name}:$it") }
            for ((path, text) in fragment.sources) {
                val file = sourceDirectory.resolve(path)
                file.parent.createDirectories()
                file.writeText(text)
                add(file.toString())
                if (isFragmented) add("-Xfragment-sources=${fragment.name}:$file")
            }
        }
    }

    private fun klib(output: Path, index: Int): Path = output.resolve("$index.klib")

    private companion object {
        const val FAILURE = "failure.txt"
        const val FINISHED = "finished"
    }
}
