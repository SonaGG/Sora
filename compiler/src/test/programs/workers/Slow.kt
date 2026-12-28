package workers

object Slow {
    val value: Int = (1..1000).sumOf { tree(4).count() }.also { Shared.creations.incrementAndGet() }
}
