package facts

class Quiet(private val volume: Int) : Voice {
    override fun sound() = volume / 2
}
