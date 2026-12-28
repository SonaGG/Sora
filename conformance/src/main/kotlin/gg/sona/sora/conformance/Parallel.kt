package gg.sona.sora.conformance

import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

class Parallel(private val threads: Int) {
    fun <T, R> map(label: String, items: List<T>, transform: (T) -> R): List<R> {
        val finished = AtomicInteger()
        return Executors.newFixedThreadPool(threads).use { executor ->
            val futures = items.map { item ->
                executor.submit(
                    Callable {
                        transform(item).also {
                            val count = finished.incrementAndGet()
                            if (count % PROGRESS_STEP == 0) println("$label: $count of ${items.size}")
                        }
                    },
                )
            }
            futures.map { it.get() }
        }
    }

    private companion object {
        const val PROGRESS_STEP = 100
    }
}
