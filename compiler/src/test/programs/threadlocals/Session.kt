package threadlocals

import kotlin.native.concurrent.ThreadLocal

@ThreadLocal
object Session {
    var requests = 1
    val label = "session $counter"

    @ThreadLocal
    object Limits {
        val maximum = 40 + names.size
    }
}
