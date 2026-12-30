package tuples

value class Fraction(val above: Int, val below: Int) : Comparable<Fraction> {
    override fun compareTo(other: Fraction): Int = (above * other.below).compareTo(other.above * below)

    override fun toString(): String = "$above/$below"
}
