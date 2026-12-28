package operands

class ClosedSink : Sink<Nothing> {
    override fun accept(value: Nothing): String = value.toString()
}
