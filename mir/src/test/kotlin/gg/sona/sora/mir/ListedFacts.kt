package gg.sona.sora.mir

class ListedFacts(private val constant: Set<Int>, private val creator: Int, private val barrier: Int) : ParameterFacts {
    val present = HashSet<Pair<Int, Int>>()
    val together = HashSet<Set<Int>>()

    override fun isConstant(field: Int): Boolean = field in constant

    override fun isPresent(function: Int, position: Int, field: Int): Boolean = function to position in present

    override fun areTogether(first: Int, second: Int): Boolean = setOf(first, second) in together

    override fun isCreator(function: Int): Boolean = function == creator

    override fun isBarrier(function: Int): Boolean = function == barrier
}
