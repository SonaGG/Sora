package inheritance

class Exclaimer : Processor<String>() {
    override fun process(value: String) = "$value!"
}
