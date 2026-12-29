package delegates

interface Seeded {
    val seed: Int

    fun doubled(value: Int): Int = value * 2

    operator fun getValue(owner: Any?, property: Any?): Int = doubled(seed)
}
