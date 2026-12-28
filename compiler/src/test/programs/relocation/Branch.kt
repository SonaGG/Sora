package relocation

class Branch(val first: Leaf, val second: Leaf, val third: Leaf) {
    val sum: Int get() = first.number + second.number * 3 + third.number * 7
}
