package replacement

class Leaf(value: Int) : Node(value, null) {
    var isMarked = false
    var letter = 'a'
    var small: Byte = 1
    var total = 0L
    var label: String? = null
}
