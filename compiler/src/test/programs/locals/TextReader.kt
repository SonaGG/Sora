package locals

class TextReader : Reader<String>(), Source<String> {
    override val initial get() = "text"
}
