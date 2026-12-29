package gg.sona.sora.conformance

class Shard(private val index: Int, private val count: Int) {
    init {
        require(index in 1..count) { "There is no shard $this" }
    }

    fun choose(tests: List<PreparedTest>): List<PreparedTest> =
        BatchPlan(Harness.BATCH_SIZE).split(tests).filterIndexed { position, _ -> position % count == index - 1 }.flatten()

    override fun toString(): String = "$index/$count"

    companion object {
        fun parse(text: String): Shard {
            val (index, count) = text.split('/').map(String::toInt)
            return Shard(index, count)
        }
    }
}
