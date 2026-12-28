package recursion

class Forward : Step() {
    var next: Step = this

    override fun advance(remaining: Int): Int = when {
        remaining == 0 || isCancelled -> 1
        else -> next.advance(remaining - 1) + next.advance(remaining - 1)
    }
}
