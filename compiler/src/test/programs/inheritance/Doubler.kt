package inheritance

class Doubler : Processor<Int>() {
    override fun process(value: Int) = value * 2
}
