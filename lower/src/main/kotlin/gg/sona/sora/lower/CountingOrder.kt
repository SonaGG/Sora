package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate

internal enum class CountingOrder(private val signed: IntPredicate, private val unsigned: IntPredicate) {
    THROUGH(IntPredicate.SLE, IntPredicate.ULE),
    UNTIL(IntPredicate.SLT, IntPredicate.ULT),
    DOWN_TO(IntPredicate.SGE, IntPredicate.UGE),
    ;

    fun entry(isUnsigned: Boolean): IntPredicate = if (isUnsigned) unsigned else signed
}
