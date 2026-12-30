package gg.sona.sora.lower

internal class Leaks {
    private val known = HashSet<Int>()
    private val waiting = HashMap<Int, ArrayList<() -> Unit>>()
    private val ready = ArrayDeque<() -> Unit>()

    val types: Set<Int> get() = known

    fun add(type: Int) {
        if (known.add(type)) waiting.remove(type)?.let(ready::addAll)
    }

    fun whenLeaked(type: Int, action: () -> Unit) {
        if (type in known) action() else waiting.getOrPut(type, ::ArrayList).add(action)
    }

    fun proceed(): Boolean {
        if (ready.isEmpty()) return false
        while (ready.isNotEmpty()) ready.removeFirst()()
        return true
    }
}
