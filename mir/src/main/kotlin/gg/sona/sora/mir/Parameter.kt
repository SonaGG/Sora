package gg.sona.sora.mir

import java.util.TreeMap

class Parameter(val function: Int, val position: Int) {
    private val byOffset = TreeMap<Int, ParameterField>()
    val receivers = ArrayList<Parameter>()
    val proven = HashSet<Int>()
    val firstReceivers = ArrayList<Parameter>()
    var isPromoted = true
        private set

    val fields: Collection<ParameterField> get() = byOffset.values

    fun add(field: ParameterField) {
        val known = byOffset.putIfAbsent(field.offset, field)
        if (known != null && known.number != field.number) keep()
    }

    fun positionOf(number: Int): Int = fields.indexOfFirst { it.number == number }

    fun keep() {
        isPromoted = false
    }
}
