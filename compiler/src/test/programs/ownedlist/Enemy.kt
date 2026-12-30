package ownedlist

import gg.sona.sora.Exclusive
import gg.sona.sora.Owned

@Owned
class Enemy(val id: Int, var life: Int) : AutoCloseable {
    @Exclusive
    fun hit(damage: Int) {
        life -= damage
    }

    override fun close() {
        Closed.count++
        Closed.sum += id
        if (life < 0) throw IllegalStateException("Enemy $id broke")
    }
}
