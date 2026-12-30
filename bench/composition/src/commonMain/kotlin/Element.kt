package composition

class Element {
    val children = ArrayList<Element>()
    var color = 0
    var label = ""

    fun checksum(): Int = children.fold(color * 31 + label.length) { sum, child -> sum * 31 + child.checksum() }
}
