package relocation

fun branch(number: Int): Branch = Branch(Leaf(number), Leaf(number + 1), Leaf(number + 2))

fun main() {
    val kept = arrayOfNulls<Branch>(1000)
    var failures = 0
    for (number in 0..<1_000_000) {
        val index = number % kept.size
        val previous = kept[index]
        if (previous != null && previous.sum != (number - kept.size) * 11 + 17) failures++
        kept[index] = branch(number)
    }
    println(failures)
}
