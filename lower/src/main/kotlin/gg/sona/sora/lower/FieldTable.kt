package gg.sona.sora.lower

internal class FieldTable {
    private val shapes = HashMap<Int, ClassShape>()
    private val tracked = HashSet<Int>()
    private val hidden = HashSet<Int>()
    private val mutableContents = ArrayList<StaticContent>()

    val contents: List<StaticContent> get() = mutableContents

    var count = 0
        private set

    fun next(): Int = ++count

    fun register(typeInfo: Int, shape: ClassShape) {
        if (shapes.put(typeInfo, shape) == null) shape.all.mapTo(tracked) { it.number }
    }

    fun hide(shape: ClassShape) {
        shape.all.mapTo(hidden) { it.number }
    }

    fun shape(typeInfo: Int): ClassShape? = shapes[typeInfo]

    fun isTracked(number: Int): Boolean = number in tracked && number !in hidden

    fun store(shape: ClassShape, values: Map<FieldSlot, StaticValue>) {
        for (slot in shape.all) {
            if (slot.representation.isReference) mutableContents.add(StaticContent(slot, values[slot]?.takeUnless { it.isNull }?.bits?.toInt()))
        }
    }
}
