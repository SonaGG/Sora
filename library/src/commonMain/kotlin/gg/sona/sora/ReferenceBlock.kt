package gg.sona.sora

import gg.sona.sora.concurrent.allocateMemory
import gg.sona.sora.concurrent.releaseMemory

private const val REFERENCE_SIZE = 4L

private val nothing = arrayOfNulls<Any?>(0)

internal class ReferenceBlock(size: Int) {
    init {
        require(size >= 0) { "Negative capacity $size" }
    }

    var elements: Array<Any?> = if (hasCollector()) arrayOfNulls(size) else nothing
        private set
    var address = if (hasCollector() || size == 0) 0L else allocateMemory(size * REFERENCE_SIZE)
        private set

    var size = size
        private set

    operator fun get(index: Int): Any? = if (hasCollector()) elements[index] else readReference(address, index)

    operator fun set(index: Int, value: Any?) {
        if (hasCollector()) elements[index] = value else writeReference(address, index, value)
    }

    fun shift(from: Int, to: Int, end: Int) {
        if (hasCollector()) {
            elements.copyInto(elements, to, from, end)
            elements.fill(null, to + end - from, end)
        } else {
            for (index in from..<end) this[index - from + to] = this[index]
        }
    }

    fun grow(size: Int) {
        if (hasCollector()) {
            elements = elements.copyOf(size)
        } else {
            val larger = allocateMemory(size * REFERENCE_SIZE)
            for (index in 0..<this.size) writeReference(larger, index, this[index])
            dispose()
            address = larger
        }
        this.size = size
    }

    fun dispose() {
        if (address != 0L) releaseMemory(address)
        address = 0
        size = 0
    }
}
