package survey

internal class Stack(var top: Node?) {
    fun sum(): Int {
        var sum = 0
        var node = top
        while (node != null) {
            sum += node.value
            node = node.next
        }
        return sum
    }
}
