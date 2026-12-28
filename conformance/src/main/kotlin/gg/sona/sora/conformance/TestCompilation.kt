package gg.sona.sora.conformance

class TestCompilation(private val store: KlibStore) {
    fun compile(tests: List<PreparedTest>): List<CompiledTest> {
        if (tests.isEmpty()) return emptyList()
        if (tests.first().needsIsolation) return tests.map(::compileAlone)
        val renamed = tests.map { it.renamed(packageFor(it.id)) }
        val result = store.produce(KlibJob.batched(renamed))
        if (result.failure == null) return renamed.map { CompiledTest(it, result.klibs, isAlone = false, failure = null) }
        if (tests.size == 1) return listOf(compileAlone(tests.single()))
        val failing = result.failingTests
        if (failing.isEmpty()) return tests.chunked((tests.size + 1) / 2).flatMap(::compile)
        val (broken, healthy) = tests.withIndex().partition { it.index in failing }
        return compile(healthy.map { it.value }) + broken.map { compileAlone(it.value) }
    }

    fun compileAlone(test: PreparedTest): CompiledTest {
        val job = try {
            KlibJob.alone(test)
        } catch (failure: IllegalArgumentException) {
            return CompiledTest(test, emptyList(), isAlone = true, failure = "Harness cannot plan the modules: ${failure.message}")
        }
        val result = store.produce(job)
        return CompiledTest(test, result.klibs, isAlone = true, failure = if (result.failure == null) null else result.firstError)
    }

    private fun packageFor(id: String): String = PACKAGE_PREFIX + id.replace(Regex("[^A-Za-z0-9]"), "_") + "_" + id.hashCode().toHexString()

    companion object {
        const val PACKAGE_PREFIX = "t_"
    }
}
