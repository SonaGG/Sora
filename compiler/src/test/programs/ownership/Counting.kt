package ownership

import gg.sona.sora.Borrowed
import gg.sona.sora.Exclusive

class Counting(override val name: String) : Stage {
    private var total = 0

    @Exclusive
    override fun advance(@Borrowed input: Handle): Int {
        total += input.writes
        return total
    }

    override fun close() = println("$name stops at $total")
}
