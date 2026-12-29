package gg.sona.sora.conformance

import java.nio.file.Path

class Harness(private val home: Path, private val kotlinHome: Path, private val options: Options, private val selection: Selection) {
    private val originals = selection.applicable.associateBy(PreparedTest::id)
    private val parallel = Parallel(options.workers)
    private val standardLibrary = kotlinHome.resolve("klib/common/stdlib")
    private val variant = when {
        options.abi != null -> KlibVariant("-klib-${options.abi}") { OlderFormat(options.abi, standardLibrary, home.resolve("out")).arguments }
        options.language != null -> KlibVariant("-language-${options.language}") { KlibVariant.language(options.language) }
        else -> null
    }
    private val compilation = TestCompilation(KlibStore(home.resolve("out/klibs"), StockCompiler(kotlinHome), kotlinHome.fileName.toString(), variant))

    fun run(): Report {
        val chosen = options.shard?.choose(selection.choose(options)) ?: selection.choose(options)
        println("${chosen.size} of ${selection.applicable.size} applicable tests chosen: ${options.selection}")
        val compiled = compile(chosen)
        System.gc()
        val (rejected, ready) = compiled.partition { it.failure != null }
        SoraRunner(home.resolve("build/programs"), standardLibrary, options).use { sora ->
            val results = parallel.map("Sora", ready) { result(it, sora) }
            return Report(selection, options, rejected.associate { it.test.id to it.failure.orEmpty() }, results.sortedBy(TestResult::id))
        }
    }

    private fun compile(chosen: List<PreparedTest>): List<CompiledTest> {
        val ids = chosen.mapTo(HashSet(), PreparedTest::id)
        val batches = if (options.runsAlone) chosen.map(::listOf) else BatchPlan(BATCH_SIZE).split(selection.applicable)
        val needed = batches.filter { batch -> batch.any { it.id in ids } }
        println("${needed.size} klib batches needed")
        val stock = Parallel(minOf(options.workers, STOCK_THREADS))
        val results = stock.map("Klibs", needed) { if (options.runsAlone) it.map(compilation::compileAlone) else compilation.compile(it) }
        return results.flatten().filter { it.test.id in ids }
    }

    private fun result(compiled: CompiledTest, sora: SoraRunner): TestResult {
        val outcome = sora.run(compiled)
        val isSuspicious = !compiled.isAlone && outcome.status !in setOf(Status.PASSED, Status.UNSUPPORTED)
        val alone = if (isSuspicious) compilation.compileAlone(originals.getValue(compiled.test.id)).takeIf { it.failure == null } else null
        if (alone == null) return describe(compiled, outcome, null)
        return describe(alone, sora.run(alone), outcome.status)
    }

    private fun describe(compiled: CompiledTest, outcome: Outcome, batchedStatus: Status?): TestResult =
        TestResult(compiled.test.id, outcome, Reasons(compiled.test.packages).describe(outcome), compiled.isAlone, batchedStatus)

    companion object {
        const val BATCH_SIZE = 40
        private const val STOCK_THREADS = 4
    }
}
