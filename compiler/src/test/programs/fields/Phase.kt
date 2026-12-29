package fields

enum class Phase(val weight: Int, val seen: Int) {
    START(probe(), probe()),
    MIDDLE(probe() + 5, probe()),
    END(probe() + 7, probe()),
}

fun probe(): Int = (Phase.MIDDLE as Phase?)?.weight ?: -1
