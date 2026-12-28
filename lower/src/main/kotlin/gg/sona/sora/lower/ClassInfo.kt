package gg.sona.sora.lower

internal class ClassInfo(val declaration: Declaration, val layout: ObjectLayout, val typeInfo: Int) {
    var id = 0
    val methods = ArrayList<Int>()

    fun setMethod(slot: Int, function: Int) {
        while (methods.size <= slot) methods.add(ObjectLayout.NO_METHOD)
        methods[slot] = function
    }

    fun isFree(slot: Int): Boolean = slot >= methods.size || methods[slot] == ObjectLayout.NO_METHOD
}
