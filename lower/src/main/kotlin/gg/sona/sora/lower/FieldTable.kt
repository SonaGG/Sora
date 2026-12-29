package gg.sona.sora.lower

internal class FieldTable {
    private val shapes = HashMap<Int, ClassShape>()
    private val declaring = HashMap<Int, ClassShape>()
    private val tracked = HashSet<Int>()
    private val hidden = HashSet<Int>()
    private val mutableContents = ArrayList<StaticContent>()

    private val distinctTypes = HashSet<Int>()
    private val distinct = HashSet<Int>()

    val contents: List<StaticContent> get() = mutableContents

    var count = ELEMENTS
        private set

    fun next(): Int = ++count

    fun register(typeInfo: Int, shape: ClassShape) {
        if (shapes.put(typeInfo, shape) != null) return
        shape.all.mapTo(tracked) { it.number }
        shape.own.forEach { declaring[it.number] = shape }
    }

    fun areTogether(first: Int, second: Int): Boolean = declaring[first]?.let { it === declaring[second] } == true

    fun hide(shape: ClassShape) {
        shape.all.mapTo(hidden) { it.number }
    }

    fun shape(typeInfo: Int): ClassShape? = shapes[typeInfo]

    fun distinguish(typeInfo: Int) {
        distinctTypes.add(typeInfo)
        shapes[typeInfo]?.all?.mapTo(distinct) { it.number }
    }

    fun hasIdentity(typeInfo: Int): Boolean = typeInfo in distinctTypes

    fun isDistinct(number: Int): Boolean = number in distinct && isTracked(number)

    fun isTracked(number: Int): Boolean = number in tracked && number !in hidden

    fun store(shape: ClassShape, values: Map<FieldSlot, StaticValue>) {
        for (slot in shape.all) {
            if (slot.representation.isReference) mutableContents.add(StaticContent(slot, values[slot]?.takeUnless { it.isNull }?.bits?.toInt()))
        }
    }

    companion object {
        const val ELEMENTS = 1
    }
}
