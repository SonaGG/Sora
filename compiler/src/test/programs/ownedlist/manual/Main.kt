package ownedlist.manual

import gg.sona.sora.Exclusive
import gg.sona.sora.NeverInline
import gg.sona.sora.OwnedList
import gg.sona.sora.TextBuffer
import gg.sona.sora.forEach
import gg.sona.sora.removeAll
import gg.sona.sora.updateEach
import ownedlist.Closed
import ownedlist.Enemy
import ownedlist.Wave

@NeverInline
private fun enemy(id: Int, life: Int): Enemy = Enemy(id, life)

private fun frames(count: Int): Long {
    var total = 0L
    OwnedList<Enemy>().use { enemies ->
        for (frame in 0..<count) {
            repeat(5) { enemies.add(enemy(frame + it, 1 + it * 3)) }
            enemies.updateEach { it.hit(1) }
            enemies.removeAll { it.life == 0 }
            enemies.forEach { total += it.id }
            enemies.swapRemove(frame % enemies.size).close()
            enemies[0] = enemy(frame, 2)
            enemies.removeAt(enemies.size / 2).close()
        }
    }
    return total
}

private fun groups(): Int {
    var total = 0
    OwnedList<Wave>(4).use { waves ->
        for (count in 1..20) {
            val wave = Wave()
            for (id in 1..count) wave.join(enemy(id, id))
            waves.add(wave)
        }
        waves.updateEach { it.hitAll(1) }
        waves.forEach { total += it.life() }
    }
    return total
}

private fun failing(): Int {
    var failures = 0
    for (round in 0..<100) {
        val list = OwnedList<Enemy>()
        for (id in 0..<10) list.add(enemy(id, if (id == round % 10) -1 else 1))
        try {
            list.close()
        } catch (failure: IllegalStateException) {
            failures++
        }
    }
    return failures
}

private fun report(@Exclusive text: TextBuffer, value: Long) {
    text.append(value)
    text.append(' ')
    text.append(Closed.count)
    text.append(' ')
    text.append(Closed.sum)
    text.println()
    Closed.count = 0
    Closed.sum = 0
}

fun main() {
    val text = TextBuffer()
    report(text, frames(20_000))
    report(text, groups().toLong())
    report(text, failing().toLong())
    text.close()
}
