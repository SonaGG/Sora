@file:OptIn(kotlin.experimental.ExperimentalNativeApi::class, kotlinx.cinterop.ExperimentalForeignApi::class)

package shared

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CFunction
import kotlinx.cinterop.COpaquePointer
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.StableRef
import kotlinx.cinterop.asStableRef
import kotlinx.cinterop.invoke
import kotlinx.cinterop.toKString

@CName("shared_mix")
fun mix(a: Byte, b: Short, c: Float, d: Double, e: Boolean, f: UInt): Double = a + b + c + d + (if (e) 100 else 0) + f.toDouble()

@CName("shared_create")
fun create(start: Long): COpaquePointer = StableRef.create(Counter(start)).asCPointer()

@CName("shared_churn")
fun churn(counter: COpaquePointer, rounds: Int): Long = counter.asStableRef<Counter>().get().churn(rounds)

@CName("shared_free")
fun free(counter: COpaquePointer) = counter.asStableRef<Counter>().dispose()

@CName("shared_length")
fun length(text: CPointer<ByteVar>?): Int = text?.toKString()?.length ?: -1

@CName("shared_visit")
fun visit(count: Int, action: CPointer<CFunction<(Int) -> Int>>): Int {
    val kept = List(count) { "kept $it" }
    return kept.indices.sumOf { action(it) + kept[it].length }
}

@CName("shared_guarded")
fun guarded(value: Int): Int = try {
    check(value > 0) { "bad $value" }
    value
} catch (failure: IllegalStateException) {
    -checkNotNull(failure.message).length
}
