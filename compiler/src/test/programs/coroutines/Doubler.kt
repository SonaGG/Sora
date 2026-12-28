package coroutines

class Doubler(private val queue: Queue) : Worker<Int> {
    override suspend fun work(input: Int): Int = queue.later(input) * 2
}
