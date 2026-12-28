package gg.sona.sora.mir

class SymbolTable {
    private val indices = LinkedHashMap<String, Int>()

    val names: Collection<String> get() = indices.keys

    fun indexOf(name: String): Int = indices.getOrPut(name) { indices.size }
}
