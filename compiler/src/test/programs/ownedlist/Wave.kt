package ownedlist

import gg.sona.sora.Consumes
import gg.sona.sora.Exclusive
import gg.sona.sora.Owned
import gg.sona.sora.OwnedList
import gg.sona.sora.forEach
import gg.sona.sora.removeAll
import gg.sona.sora.updateEach

@Owned
class Wave : AutoCloseable {
    private val enemies = OwnedList<Enemy>()

    val size: Int get() = enemies.size

    @Exclusive
    fun join(@Consumes enemy: Enemy) = enemies.add(enemy)

    @Exclusive
    fun hitAll(damage: Int) {
        enemies.updateEach { it.hit(damage) }
        enemies.removeAll { it.life == 0 }
    }

    fun life(): Int {
        var total = 0
        enemies.forEach { total += it.life }
        return total
    }

    override fun close() = enemies.close()
}
