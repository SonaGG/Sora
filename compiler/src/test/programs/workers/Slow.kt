package workers

object Slow {
    val value: Int = (1..100).sumOf { tree(4).count() }.also { Shared.creations.incrementAndGet() }
}
