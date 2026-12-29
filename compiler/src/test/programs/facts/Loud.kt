package facts

class Loud(private val volume: Int) : Voice {
    override fun sound() = volume * 2
}
