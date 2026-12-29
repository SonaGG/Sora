package fields

object Trace {
    val names = ArrayList<String>()

    fun add(phase: Phase) {
        names += "${phase.name} ${phase.weight} ${phase.visits}"
    }
}
