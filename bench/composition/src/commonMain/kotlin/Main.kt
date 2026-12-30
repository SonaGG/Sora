package composition

import kotlin.time.TimeSource

private const val PANELS = 40
private const val CARDS = 40
private const val WARMUP = 5

fun main(arguments: Array<String>) {
    val samples = arguments.firstOrNull()?.toInt() ?: 40
    val panels = List(PANELS) { PanelState(it, CARDS) }
    val host = Host { Screen(panels) }
    measure("card", samples, 200, host) { panels[it % PANELS].cards[it * 7 % CARDS].likes++ }
    measure("accent", samples, 100, host) { panels[it % PANELS].accent += 3 }
    measure("theme", samples, 2, host) { panels.forEach { panel -> panel.accent += 5 } }
    measure("toggle", samples, 2, host) { panels.forEach { panel -> panel.cards.forEach { card -> card.isOpen = !card.isOpen } } }
    measure("reorder", samples, 2, host) { panels.forEach { panel -> panel.cards = panel.cards.asReversed().toList() } }
    host.close()
}

private fun measure(name: String, samples: Int, repeats: Int, host: Host, change: (Int) -> Unit) {
    var step = 0
    val times = List(samples + WARMUP) {
        val start = TimeSource.Monotonic.markNow()
        repeat(repeats) { host.update { change(step++) } }
        start.elapsedNow().inWholeNanoseconds / repeats
    }.drop(WARMUP).sorted()
    println("$name ${times[times.size / 2]} ${times.first()} ${host.root.checksum()}")
}
