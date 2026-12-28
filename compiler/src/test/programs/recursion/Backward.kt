package recursion

class Backward(private val next: Forward) : Step() {
    override fun advance(remaining: Int): Int = next.advance(remaining) xor remaining
}
