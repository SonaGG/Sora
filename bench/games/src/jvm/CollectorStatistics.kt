package gg.sona.sora.games.platform

import java.lang.management.ManagementFactory

class CollectorStatistics {
    private val beans = ManagementFactory.getGarbageCollectorMXBeans().filterNot { "Concurrent" in it.name }
    private var firstCount = -1L
    private var firstTime = 0L

    fun start() {
        if (firstCount >= 0) return
        firstCount = beans.sumOf { it.collectionCount }
        firstTime = beans.sumOf { it.collectionTime }
    }

    fun sample() = Unit

    fun summary(): String {
        val count = beans.sumOf { it.collectionCount } - firstCount
        val time = beans.sumOf { it.collectionTime } - firstTime
        return "collections=$count pauses=$count total=${time * 1_000_000} longest=-1"
    }
}
