package ownedlist

import gg.sona.sora.Borrowed
import gg.sona.sora.OwnedList
import gg.sona.sora.forEach
import gg.sona.sora.removeAll
import gg.sona.sora.updateEach

private fun ids(@Borrowed list: OwnedList<Enemy>): String {
    var text = ""
    for (index in list.indices) text += "${list[index].id} "
    return text + "of ${list.size}"
}

private fun filled(count: Int): OwnedList<Enemy> {
    val list = OwnedList<Enemy>()
    for (id in 0..<count) list.add(Enemy(id, id % 4))
    return list
}

private fun taking() {
    val list = filled(10)
    val moved = list.removeAt(2)
    println("${moved.id} ${ids(list)}")
    moved.close()
    val swapped = list.swapRemove(0)
    println("${swapped.id} ${ids(list)}")
    swapped.close()
    list.removeLast().close()
    println(ids(list))
    println(Closed.take())
    list[1] = Enemy(100, 1)
    val old = list.replace(2, Enemy(200, 1))
    println("${old.id} ${ids(list)} ${Closed.take()}")
    list.add(old)
    list.exclusive(0).hit(-5)
    println(list[0].life)
    list.close()
    println(Closed.take())
}

private fun filtering() {
    val list = filled(1000)
    list.reserve(2000)
    list.removeAll { it.life == 1 }
    println("${list.size} ${Closed.take()}")
    list.removeAll { it.id >= 500 }
    println("${list.size} ${list[list.size - 1].id} ${Closed.take()}")
    list.clear()
    println("${list.isEmpty} ${Closed.take()}")
    list.add(Enemy(7, 1))
    println(ids(list))
    list.close()
    println(Closed.take())
}

private fun nested() {
    OwnedList<OwnedList<Enemy>>(2).use { groups ->
        for (count in 1..3) groups.add(filled(count))
        var total = 0
        groups.forEach { group -> group.forEach { total += it.id } }
        println(total)
        groups.exclusive(0).add(Enemy(50, 1))
        println(ids(groups[0]))
    }
    println(Closed.take())
}

private fun wave() {
    val wave = Wave()
    for (id in 1..8) wave.join(Enemy(id, id))
    repeat(3) { wave.hitAll(1) }
    println("${wave.size} ${wave.life()} ${Closed.take()}")
    wave.close()
    println(Closed.take())
}

private fun failures() {
    val list = filled(6)
    println(runCatching { list[6].id }.exceptionOrNull()?.message)
    println(runCatching { list.removeAt(-1).close() }.exceptionOrNull()?.message)
    println(runCatching { list[9] = Enemy(9, 1) }.exceptionOrNull()?.message)
    println(Closed.take())
    println(runCatching { list.removeAll { if (it.id == 3) error("stops at ${it.id}") else it.id == 1 } }.exceptionOrNull()?.message)
    println("${ids(list)} ${Closed.take()}")
    list.updateEach { if (it.id % 2 == 0) it.hit(100) }
    val failure = runCatching { list.close() }.exceptionOrNull()
    println("${failure?.message} ${failure?.suppressedExceptions?.map { it.message }} ${Closed.take()}")
    println(runCatching { OwnedList<Enemy>(-1).close() }.exceptionOrNull()?.message)
}

fun main() {
    taking()
    filtering()
    nested()
    wave()
    failures()
}
