package gg.sona.sora.conformance

import java.security.MessageDigest

class KlibJob(val units: List<KlibUnit>, val arguments: List<String>) {
    fun key(compilerVersion: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
        fun add(value: Any) {
            val bytes = value.toString().toByteArray()
            digest.update("${bytes.size}:".toByteArray())
            digest.update(bytes)
        }
        add(compilerVersion)
        add(arguments)
        for (unit in units) {
            add(unit.name)
            add(unit.dependencies)
            add(unit.friends)
            for (fragment in unit.fragments) {
                add(fragment.name)
                add(fragment.refines)
                for ((path, text) in fragment.sources) {
                    add(path)
                    add(text)
                }
            }
        }
        return digest.digest().toHexString().take(KEY_LENGTH)
    }

    companion object {
        private const val KEY_LENGTH = 24

        fun alone(test: PreparedTest): KlibJob {
            val indices = test.units.withIndex().associate { (index, unit) -> unit.name to index }
            val units = test.units.map { unit ->
                val fragments = unit.fragments.map { KlibFragment(it.name, it.refines, sources(0, it)) }
                KlibUnit(unit.name, fragments, unit.dependencies.map(indices::getValue), unit.friends.map(indices::getValue))
            }
            return KlibJob(units, arguments(listOf(test)))
        }

        fun batched(tests: List<PreparedTest>): KlibJob {
            val layers = ArrayList<MutableMap<String, String>>()
            tests.forEachIndexed { index, test ->
                val depths = HashMap<String, Int>()
                for (unit in test.units) {
                    val depth = unit.dependencies.maxOfOrNull { depths.getValue(it) + 1 } ?: 0
                    depths[unit.name] = depth
                    if (depth == layers.size) layers += LinkedHashMap()
                    unit.fragments.forEach { layers[depth] += sources(index, it) }
                }
            }
            val usesFriends = tests.any { test -> test.units.any { it.friends.isNotEmpty() } }
            val units = layers.mapIndexed { depth, sources ->
                val previous = (0..<depth).toList()
                KlibUnit("layer$depth", listOf(KlibFragment("main", emptyList(), sources)), previous, if (usesFriends) previous else emptyList())
            }
            return KlibJob(units, arguments(tests))
        }

        private fun sources(index: Int, module: TestModule): Map<String, String> =
            module.files.associate { "$index/${module.name}/${it.name}" to it.text }

        private fun arguments(tests: List<PreparedTest>): List<String> =
            tests.first().arguments + (COMMON_OPT_INS + tests.flatMap(PreparedTest::optIns)).distinct().sorted().map { "-opt-in=$it" }

        private val COMMON_OPT_INS = listOf(
            "kotlin.ExperimentalStdlibApi",
            "kotlin.contracts.ExperimentalContracts",
            "kotlin.native.internal.InternalForKotlinNative",
            "kotlinx.cinterop.ExperimentalForeignApi",
        )
    }
}
