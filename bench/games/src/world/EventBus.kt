package gg.sona.sora.games.world

class EventBus {
    private val listeners = mutableListOf<(GameEvent) -> Unit>()
    private var pending = mutableListOf<GameEvent>()

    var dispatched = 0L
        private set

    fun subscribe(listener: (GameEvent) -> Unit) {
        listeners += listener
    }

    inline fun <reified T : GameEvent> on(crossinline action: (T) -> Unit) = subscribe { if (it is T) action(it) }

    fun publish(event: GameEvent) {
        pending += event
    }

    fun dispatch() {
        val events = pending
        pending = mutableListOf()
        events.forEach { event -> listeners.forEach { it(event) } }
        dispatched += events.size
    }
}
