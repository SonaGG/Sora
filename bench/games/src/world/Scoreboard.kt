package gg.sona.sora.games.world

class Scoreboard(world: World) {
    private val kills = mutableMapOf<Team, Int>()
    private val streaks = mutableMapOf<Int, Int>()
    private val messages = ArrayDeque<String>()

    init {
        world.events.on<GameEvent.Died> { death ->
            val killer = world.teams[death.killer]
            if (killer != null) kills[killer] = (kills[killer] ?: 0) + 1
            streaks.remove(death.entity)
            val streak = (streaks[death.killer] ?: 0) + 1
            streaks[death.killer] = streak
            if (streak >= 3) announce("#${death.killer} (${killer?.title}) is on a streak of $streak")
        }
        world.events.on<GameEvent.Arrived> { if (it.steps > 40) announce("#${it.entity} walked ${it.steps} tiles") }
    }

    fun standings() = kills.entries.sortedWith(compareByDescending<Map.Entry<Team, Int>> { it.value }.thenBy { it.key })
        .mapIndexed { index, (team, count) -> "${index + 1}. ${team.title.padEnd(8)} ${count.toString().padStart(6)}" }

    fun leaders() = streaks.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key }).take(5)
        .joinToString { (entity, count) -> "#$entity x$count" }

    fun recentMessages(): List<String> = messages.toList()

    private fun announce(message: String) {
        messages.addLast(message)
        if (messages.size > 6) messages.removeFirst()
    }
}
