@file:Suppress("INVISIBLE_MEMBER", "INVISIBLE_REFERENCE")

package boxes

import kotlin.concurrent.Volatile
import kotlin.concurrent.compareAndExchangeField
import kotlin.concurrent.compareAndSetField
import kotlin.concurrent.getAndSetField

class Holder(@Volatile var flag: Boolean, @Volatile var ratio: Double, val count: Int?) {
    fun exchange() {
        println(flag)
        flag = false
        println(flag)
        println(this::flag.compareAndSetField(true, true))
        println(this::flag.compareAndExchangeField(false, true))
        println(this::flag.getAndSetField(false))
        ratio += 1
        println("$flag $ratio")
    }
}
