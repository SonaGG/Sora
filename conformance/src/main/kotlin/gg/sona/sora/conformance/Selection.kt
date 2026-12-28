package gg.sona.sora.conformance

import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.readText
import kotlin.io.path.relativeTo
import kotlin.io.path.walk
import kotlin.random.Random

class Selection(val discovered: Int, val skipped: Map<String, List<String>>, val applicable: List<PreparedTest>) {
    fun choose(options: Options): List<PreparedTest> {
        val matching = applicable.filter { options.filter?.containsMatchIn(it.id) ?: true }
        val sample = options.sample ?: return matching
        val chosen = matching.shuffled(Random(options.seed)).take(sample).mapTo(HashSet(), PreparedTest::id)
        return matching.filter { it.id in chosen }
    }

    companion object {
        fun load(directory: Path, applicability: Applicability): Selection {
            val parser = BoxTestParser()
            val preparer = TestPreparer()
            val files = directory.walk().filter { it.extension == "kt" }.sortedBy { it.invariantSeparatorsPathString }
            val tests = files.map { parser.parse(it.relativeTo(directory).invariantSeparatorsPathString.removeSuffix(".kt"), it.readText()) }.toList()
            val reasons = tests.associateWith(applicability::skipReason)
            val skipped = tests.filter { reasons[it] != null }.groupBy({ checkNotNull(reasons[it]) }, BoxTest::id)
            return Selection(tests.size, skipped, tests.filter { reasons[it] == null }.map(preparer::prepare))
        }
    }
}
