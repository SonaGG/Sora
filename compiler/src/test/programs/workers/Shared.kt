package workers

import kotlin.concurrent.AtomicInt

object Shared {
    val creations = AtomicInt(0)
    val cleanups = AtomicInt(0)
}
