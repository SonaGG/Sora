package rejected.lists

import gg.sona.sora.Borrowed
import gg.sona.sora.OwnedList
import gg.sona.sora.forEach
import gg.sona.sora.removeAll
import gg.sona.sora.updateEach
import rejected.Handle

private fun usesMovedElement() {
    val list = OwnedList<Handle>()
    val handle = Handle("moved")
    list.add(handle)
    println(handle.name)
    list.close()
}

private fun usesElementAfterClose() {
    val list = OwnedList<Handle>()
    list.add(Handle("closed"))
    val first = list[0]
    list.close()
    println(first.name)
}

private fun addsWhileLent() {
    val list = OwnedList<Handle>()
    list.add(Handle("lent"))
    val first = list[0]
    list.add(Handle("next"))
    println(first.name)
    list.close()
}

private fun changesInLoop() {
    val list = OwnedList<Handle>()
    list.forEach { if (it.writes > 0) list.clear() }
    list.updateEach { list.add(Handle("more")) }
    list.removeAll { list.isEmpty || list.removeAt(0).finish().isEmpty() }
    list.close()
}

private fun writesSharedElement(@Borrowed list: OwnedList<Handle>) {
    list[0].write()
    list.forEach { it.write() }
    list.add(Handle("borrowed"))
}

private fun keepsLentElement() {
    val list = OwnedList<Handle>()
    var kept: Handle? = null
    list.forEach { kept = it }
    list.close()
    println(kept?.name)
}

private fun closesLentElement() {
    val list = OwnedList<Handle>()
    list[0].close()
    list.forEach { it.close() }
    list.close()
}

private fun dropsRemoved() {
    val list = OwnedList<Handle>()
    list.removeLast()
    list.close()
}

private fun neverCloses() {
    val list = OwnedList<Handle>()
    list.add(Handle("open"))
}
