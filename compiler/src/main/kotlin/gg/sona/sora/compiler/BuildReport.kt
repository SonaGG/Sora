package gg.sona.sora.compiler

import java.util.EnumMap
import java.util.concurrent.ConcurrentSkipListSet

class BuildReport {
    private val durations = EnumMap<BuildPhase, Long>(BuildPhase::class.java)

    private val names = ConcurrentSkipListSet<String>()

    val warnings = ArrayList<String>()

    val compiledUnits: Set<String> get() = names

    val nanoseconds: Map<BuildPhase, Long> get() = durations

    internal inline fun <T> measure(phase: BuildPhase, action: () -> T): T {
        val start = System.nanoTime()
        try {
            return action()
        } finally {
            add(phase, System.nanoTime() - start)
        }
    }

    internal fun compiled(unit: String) {
        names.add(unit)
    }

    @PublishedApi
    internal fun add(phase: BuildPhase, duration: Long) {
        durations.merge(phase, duration, Long::plus)
    }
}
