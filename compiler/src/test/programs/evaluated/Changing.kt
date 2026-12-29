package evaluated

object Changing {
    val before = Registry.total

    init {
        Registry.total += 5
    }
}
