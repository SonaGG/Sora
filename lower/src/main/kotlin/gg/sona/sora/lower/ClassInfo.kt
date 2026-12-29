package gg.sona.sora.lower

internal class ClassInfo(
    val name: String,
    val supertypes: List<Declaration>,
    val superclass: Declaration?,
    val layout: ObjectLayout,
    val typeInfo: Int,
    val typeName: TypeName,
    val closure: Closure? = null,
    val function: Declaration? = null,
) {
    var id = 0
    var symbol: String? = null
    var neverSuspends = false
    val methods = ArrayList<Int>()

    fun setMethod(slot: Int, function: Int) {
        while (methods.size <= slot) methods.add(ObjectLayout.NO_METHOD)
        methods[slot] = function
    }

    fun isFree(slot: Int): Boolean = slot >= methods.size || methods[slot] == ObjectLayout.NO_METHOD
}
