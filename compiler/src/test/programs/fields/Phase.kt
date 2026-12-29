package fields

enum class Phase(val weight: Int, val seen: Int) {
    START(probe(), probe()),
    MIDDLE(probe() + 5, probe()),
    END(probe() + 7, probe()),
    ;

    var visits = 0

    init {
        for (step in 0..<weight) {
            visits += step * seen
            if (visits > 1000) println("$name $visits ${describe(Registry.last)}")
        }
        Trace.add(this)
    }
}

fun probe(): Int = (Phase.MIDDLE as Phase?)?.weight ?: -1
