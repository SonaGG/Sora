package gg.sona.sora.server

import gg.sona.sora.codegen.Target

class TuningOptions(flags: List<String>, target: Target) {
    private val used = HashMap<String, String>()
    private val notes = ArrayList<String>()

    val warnings: List<String> get() = notes

    val cpu: String
    val features: String
    val isSmall: Boolean
    val collectsAlways: Boolean
    val checksCasts: Boolean?
    val collects: Boolean
    val libraries: List<String>

    init {
        for ((name, value) in settings(flags, BINARY, ',')) {
            val problem = BinaryOptions.problem(name, value)
            if (problem == null) accept(name, value) else notes.add(problem)
        }
        for ((name, value) in settings(flags, OVERRIDES, ';')) {
            val owner = name.substringAfter('.', target.klibName)
            if (owner == target.klibName) accept(name.substringBefore('.'), value)
        }
        cpu = used[CPU] ?: target.baselineCpu
        features = used[FEATURES].orEmpty()
        isSmall = used[SMALL].toBoolean()
        collectsAlways = used[SCHEDULER] != null
        collects = used[COLLECTOR] == null
        libraries = withoutStockSymbols(used[LIBRARIES].orEmpty().split(' ').filter(String::isNotEmpty))
        checksCasts = used[CASTS]?.toBoolean() ?: if (CASTS_FLAG in flags) true else null
    }

    private fun accept(name: String, value: String) {
        val isUsed = when (name) {
            SCHEDULER -> value.equals("aggressive", ignoreCase = true)
            COLLECTOR -> value.equals("noop", ignoreCase = true)
            else -> name in HONOURED
        }
        if (isUsed) used[name] = value else notes.add("$name=$value has no effect in Sora")
    }

    private fun withoutStockSymbols(options: List<String>): List<String> {
        val replaced = options.indices.filter { options[it] == DEFINE && options.getOrNull(it + 1)?.substringAfter('=').orEmpty().startsWith(STOCK) }
        return options.filterIndexed { index, _ -> index !in replaced && index - 1 !in replaced }
    }

    private fun settings(flags: List<String>, prefix: String, separator: Char): List<Pair<String, String>> =
        flags.filter { it.startsWith(prefix) }
            .flatMap { it.removePrefix(prefix).split(separator) }
            .filter(String::isNotEmpty)
            .map { it.substringBefore('=').trim() to it.substringAfter('=', "").trim() }

    private companion object {
        const val BINARY = "-Xbinary="
        const val OVERRIDES = "-Xoverride-konan-properties="
        const val CASTS_FLAG = "-Xgeneric-safe-casts"
        const val CPU = "targetCpu"
        const val FEATURES = "targetCpuFeatures"
        const val SMALL = "smallBinary"
        const val CASTS = "genericSafeCasts"
        const val LIBRARIES = "linkerKonanFlags"
        const val DEFINE = "--defsym"
        const val STOCK = "Konan_"
        const val COLLECTOR = "gc"
        const val SCHEDULER = "gcSchedulerType"
        val HONOURED = setOf(CPU, FEATURES, SMALL, CASTS, LIBRARIES)
    }
}
