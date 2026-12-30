package tuples

value class Labelled(val text: String, val position: Vector, val tags: List<String>) : Described {
    override fun describe(): String = "$text at $position with ${tags.size}"

    override fun moved(by: Vector): Vector = position + by
}
