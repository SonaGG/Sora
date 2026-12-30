package gg.sona.sora.lower

internal class FieldTable {
    private val shapes = HashMap<Int, ClassShape>()
    private val declaring = HashMap<Int, ClassShape>()
    private val tracked = HashSet<Int>()
    private val hidden = HashSet<Int>()
    private val filled = LinkedHashMap<Int, List<StaticContent>>()

    private val distinctTypes = HashSet<Int>()
    private val distinct = HashSet<Int>()

    val contents: Map<Int, List<StaticContent>> get() = filled

    var count = ELEMENTS
        private set

    fun next(): Int = ++count

    fun register(typeInfo: Int, shape: ClassShape) {
        if (shapes.put(typeInfo, shape) != null) return
        shape.all.mapTo(tracked) { it.number }
        shape.ownParts.forEach { declaring[it.number] = shape }
    }

    fun replace(typeInfo: Int, shape: ClassShape) {
        shapes[typeInfo] = shape
        shape.all.mapTo(tracked) { it.number }
        shape.ownParts.forEach { declaring[it.number] = shape }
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

    fun store(global: Int, shape: ClassShape, targets: Map<Int, Int>) {
        filled[global] = shape.all.filter { it.representation.isReference }.map { StaticContent(it, targets[it.offset]) }
    }

    companion object {
        const val ELEMENTS = 1
    }
}
