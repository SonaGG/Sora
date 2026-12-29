package gg.sona.sora.fuzz.generate

import kotlin.random.Random

class Choices private constructor(private val random: Random?, private val replayed: IntArray) {
    private val taken = ArrayList<Int>()

    val values: IntArray get() = taken.toIntArray()

    fun next(bound: Int): Int {
        if (bound <= 1) return 0
        val value = when {
            taken.size < replayed.size -> replayed[taken.size] % bound
            random != null && taken.size < LIMIT -> random.nextInt(bound)
            else -> 0
        }
        taken.add(value)
        return value
    }

    fun chance(percent: Int): Boolean = next(100) >= 100 - percent

    fun count(range: IntRange): Int = range.first + next(range.last - range.first + 1)

    fun <T> pick(options: List<T>): T = options[next(options.size)]

    companion object {
        private const val LIMIT = 6000

        fun random(seed: Long): Choices = Choices(Random(seed), IntArray(0))

        fun replay(values: IntArray): Choices = Choices(null, values)
    }
}
