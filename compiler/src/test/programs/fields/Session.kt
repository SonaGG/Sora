package fields

import kotlin.native.concurrent.ThreadLocal

@ThreadLocal
object Session {
    var shape: Shape = Circle(2)
}
