package facts

class Echo(private val source: Voice) : Voice {
    override fun sound() = source.sound() - 1
}
