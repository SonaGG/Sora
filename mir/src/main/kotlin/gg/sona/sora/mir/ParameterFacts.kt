package gg.sona.sora.mir

interface ParameterFacts {
    fun isConstant(field: Int): Boolean

    fun isPresent(function: Int, position: Int, field: Int): Boolean

    fun areTogether(first: Int, second: Int): Boolean

    fun isCreator(function: Int): Boolean

    fun isBarrier(function: Int): Boolean
}
