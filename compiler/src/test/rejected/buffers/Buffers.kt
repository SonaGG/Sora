package rejected.buffers

import gg.sona.sora.Borrowed
import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.NativeBuffer
import gg.sona.sora.Slice
import gg.sona.sora.parallelFor
import gg.sona.sora.parallelSlices
import gg.sona.sora.set
import rejected.Handle

var kept: Any? = null

fun visit(@Borrowed handle: Handle, @Borrowed action: (Handle) -> Unit) = action(handle)

fun change(@Exclusive handle: Handle, @Borrowed action: (Handle) -> Unit) = action(handle)

fun changeAll(@Exclusive handle: Handle, @Exclusive action: (Handle) -> Unit) = action(handle)

fun forgetsBuffer() {
    val buffer = NativeBuffer(3) { it }
    println(buffer.size)
}

fun usesSliceAfterClose() {
    val buffer = NativeBuffer(3) { it }
    val slice = buffer.slice()
    buffer.close()
    println(slice.size)
}

fun returnsSlice(): Any {
    val buffer = NativeBuffer(3) { it }
    val slice = buffer.slice()
    buffer.close()
    return slice
}

fun writesSharedSlice(@Borrowed slice: Slice<Int>) {
    slice[0] = 1
}

fun writesSharedBuffer(@Borrowed buffer: NativeBuffer<Int>) {
    buffer[0] = 1
}

fun writesInParallel(@Exclusive buffer: NativeBuffer<Int>) = parallelFor(0..<3) { buffer[it] = it }

fun keepsSlice(@Exclusive buffer: NativeBuffer<Int>) = buffer.parallelSlices { _, slice -> kept = slice }

fun keepsSliceInVariable(@Exclusive buffer: NativeBuffer<Int>) {
    var last: Slice<Int>? = null
    visitSlice(buffer) { last = it }
    println(last?.size)
}

fun visitSlice(@Borrowed buffer: NativeBuffer<Int>, @Borrowed action: (Slice<Int>) -> Unit) = action(buffer.slice())

fun changesReceived(@Borrowed handle: Handle) = visit(handle) { it.write() }

fun closesReceived(@Borrowed handle: Handle) = visit(handle) { it.close() }

fun changesReceivedExclusively(@Exclusive handle: Handle) = changeAll(handle) { it.write() }

fun usesBothInLambda(@Exclusive handle: Handle) = changeAll(handle) { it.write(); println(handle.name) }

fun closesByReference(@Borrowed handle: Handle) = visit(handle, Handle::close)

fun changesByReference(@Borrowed handle: Handle) = visit(handle, Handle::write)

fun passesChangingLambdaOn(@Borrowed handle: Handle, @Exclusive action: (Handle) -> Unit) = visit(handle, action)

fun changesThroughVariable(@Borrowed handle: Handle) {
    val action = { value: Handle -> value.write() }
    visit(handle, action)
}

fun invokesWithSharedValue(@Borrowed handle: Handle, @Exclusive action: (Handle) -> Unit) = action(handle)

fun consumesReceived(@Borrowed handle: Handle) = visit(handle) { consume(it) }

fun consume(@Consumes handle: Handle) = handle.close()

fun invokesTwice(@Exclusive handle: Handle, @Exclusive action: (Handle, Handle) -> Unit) = action(handle, handle)

fun closesAfterInvoking(handle: Handle, @Exclusive action: (Handle) -> Unit) {
    handle.close()
    action(handle)
}
