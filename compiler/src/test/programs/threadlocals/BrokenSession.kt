package threadlocals

import kotlin.native.concurrent.ThreadLocal

@ThreadLocal
object BrokenSession {
    val label: String = throw IllegalStateException("session")
}
