package gg.sona.sora

import gg.sona.sora.concurrent.allocateMemory
import gg.sona.sora.concurrent.releaseMemory

@Owned
@Send
@Sync
@Trusted
public class NativeBuffer<T> @PublishedApi internal constructor(size: Int, elementSize: Int) : AutoCloseable {
    @PublishedApi
    internal var boxed: Array<Any?>? = if (elementSize == 0) arrayOfNulls(size) else null
        private set

    @PublishedApi
    internal var address: Long = if (elementSize == 0) 0 else allocateMemory(maxOf(size.toLong() * elementSize, 1L))
        private set

    public var size: Int = size
        private set

    @Borrowed
    public fun slice(from: Int = 0, to: Int = size): Slice<T> = Slice(this, from, to)

    @Borrowed
    @Exclusive
    public fun exclusiveSlice(from: Int = 0, to: Int = size): Slice<T> = Slice(this, from, to)

    override fun close() {
        val memory = address
        size = 0
        boxed = null
        address = 0
        if (memory != 0L) releaseMemory(memory)
    }
}
