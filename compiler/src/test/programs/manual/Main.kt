package manual

import gg.sona.sora.Arc
import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive
import gg.sona.sora.Mutex
import gg.sona.sora.NativeBuffer
import gg.sona.sora.NeverInline
import gg.sona.sora.TextBuffer
import gg.sona.sora.get
import gg.sona.sora.indices
import gg.sona.sora.parallel
import gg.sona.sora.parallelFill
import gg.sona.sora.parallelFor
import gg.sona.sora.parallelSlices
import gg.sona.sora.set

private const val ROUNDS = 2000

private fun report(@Exclusive text: TextBuffer, name: String) {
    text.append(name)
    text.append(' ')
    text.append(Tally.count)
    text.append(' ')
    text.append(Tally.sum)
    text.println()
}

private fun stacks() {
    for (round in 0..<ROUNDS) {
        TileStack().use { stack ->
            for (id in 0..<100) stack.push(Tile(id))
            for (index in 0..<50) stack.pop()?.close()
        }
    }
}

@NeverInline
private fun shape(index: Int): Shape = if (index % 2 == 0) Box(index) else Circle(index.toDouble())

private fun shapes(): Double {
    var area = 0.0
    for (index in 0..<ROUNDS) shape(index).use { area += it.area }
    return area
}

private fun failures(): Int {
    var failed = 0
    for (id in 0..<300) {
        try {
            Fragile(id).use { if (id % 5 == 0) error("Fails for $id") }
        } catch (failure: IllegalStateException) {
            failed += 1 + failure.suppressedExceptions.size * 1000
        } catch (_: IllegalArgumentException) {
            failed += 1000000
        }
    }
    return failed
}

@NeverInline
private fun record(id: Int): Record = Record(id)

private fun records(): Int {
    var clean = 0
    for (id in 0..<ROUNDS) {
        val record = record(id)
        if (record.isNew) clean++
        record.fill()
        record.close()
    }
    return clean
}

@NeverInline
private fun eased(@Borrowed values: NativeBuffer<Int>, @Borrowed ease: (Float, Boolean) -> Float): Float {
    var total = 0f
    for (index in values.indices.reversed() step 3) total += ease(values[index].toFloat(), index % 2 == 0)
    return total
}

@NeverInline
private fun repeated(count: Int, @Borrowed action: (Int) -> Unit) {
    for (index in 0..<count) action(index)
}

private fun lambdas(@Borrowed values: NativeBuffer<Int>, factor: Int): Int {
    var total = 0
    for (index in values.indices) total += values[index] * factor
    return total
}

private fun shared() {
    for (round in 0..<100) {
        val tile = Arc(Tile(round))
        parallel {
            for (worker in 0..<8) {
                val own = tile.clone()
                job {
                    for (step in 0..<100) own.clone().use { check(it.value.id == round) }
                    own.close()
                }
            }
        }
        tile.close()
    }
}

private fun locked(): Int {
    val stack = Mutex(TileStack())
    parallelFor(0..<10000, 10) { id ->
        val tile = Tile(id)
        stack.withLock { it.push(tile) }
        if (id % 2 == 0) stack.withLock { it.pop() }?.close()
    }
    val size = stack.withLock { it.size }
    stack.close()
    return size
}

private fun failingJobs(): Int {
    var failed = 0
    for (round in 0..<50) {
        try {
            parallel {
                for (worker in 0..<4) job { if (worker == round % 4) error("Job $worker fails") }
            }
        } catch (_: IllegalStateException) {
            failed++
        }
    }
    return failed
}

fun main() {
    TextBuffer(1).use { text ->
        stacks()
        report(text, "stacks")
        text.append(shapes())
        text.println()
        report(text, "shapes")
        text.append(failures())
        text.println()
        report(text, "failures")
        NativeBuffer(1000) { it }.use { values ->
            repeated(values.size) { values[it] = values[it] + it }
            text.append(lambdas(values, 3))
            text.println()
            text.append(eased(values) { value, isEven -> if (isEven) value * 2 else value })
            text.append(' ')
            text.append(eased(values) { value, _ -> value + 0.5f })
            text.println()
            values.parallelFill { it * 2 }
            values.parallelSlices { start, slice -> for (index in slice.indices) slice[index] = slice[index] + start + index }
            text.append(lambdas(values, 1))
            text.println()
        }
        text.append(records())
        text.println()
        shared()
        report(text, "shared")
        text.append(locked())
        text.println()
        report(text, "locked")
        text.append(failingJobs())
        text.println()
        text.append(Long.MIN_VALUE)
        text.append(' ')
        text.append(-1.5f)
        text.append(' ')
        text.append(1.0E-9)
        text.append(" é€😀")
        text.append('ß')
        text.append(false)
        text.println()
    }
}
