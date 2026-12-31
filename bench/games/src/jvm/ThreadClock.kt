package gg.sona.sora.games.platform

import java.lang.management.ManagementFactory

class ThreadClock {
    private val time: () -> Long =
        if (System.getProperty("os.name").startsWith("Windows")) WindowsCycles()::read else ManagementFactory.getThreadMXBean()::getCurrentThreadCpuTime

    fun read(): Long = time()
}
