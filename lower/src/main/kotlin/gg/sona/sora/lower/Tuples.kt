package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class Tuples(private val builder: MirBuilder) {
    private val known = ArrayList<IntArray>()

    fun isTuple(value: Int): Boolean = value < Flow.NONE

    fun create(parts: IntArray): Int {
        known.add(parts)
        return FIRST - known.lastIndex
    }

    fun parts(value: Int): IntArray = if (isTuple(value)) known[FIRST - value] else intArrayOf(value)

    fun slice(value: Int, first: Int, representation: Representation): Int {
        val parts = parts(value)
        return if (representation.isTuple) create(parts.copyOfRange(first, first + representation.parts.size)) else parts[first]
    }

    fun join(values: List<Int>): Int = values.singleOrNull() ?: create(values.flatMap { parts(it).asList() }.toIntArray())

    fun spread(values: IntArray): IntArray = if (values.any(::isTuple)) values.flatMap { parts(it).asList() }.toIntArray() else values

    fun fits(value: Int, representation: Representation): Boolean {
        if (!representation.isTuple) return !isTuple(value) && builder.type(value) == representation.type
        val parts = parts(value)
        return isTuple(value) && parts.size == representation.parts.size && parts.indices.all { builder.type(parts[it]) == representation.parts[it].type }
    }

    fun send(value: Int): Int {
        if (!isTuple(value)) return value
        val parts = parts(value)
        return builder.pack(IntArray(parts.size) { if (builder.type(parts[it]) == MirType.REF) builder.encode(parts[it]) else parts[it] })
    }

    fun receive(call: Int, representation: Representation): Int = create(
        IntArray(representation.parts.size) { index ->
            val part = representation.parts[index]
            if (part.isReference) builder.decode(builder.extract(call, index, MirType.NARROW)) else builder.extract(call, index, part.type)
        },
    )

    private companion object {
        const val FIRST = Flow.NONE - 1
    }
}
