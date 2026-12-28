package gg.sona.sora.lower

import gg.sona.sora.klib.CityHash

internal object ComparisonOperands {
    private val COMPARED = listOf(Representation.INT, Representation.LONG, Representation.FLOAT, Representation.DOUBLE)

    private val operands: Map<Long, Representation> = buildMap {
        for (name in listOf("less", "lessOrEqual", "greater", "greaterOrEqual")) for (type in COMPARED) put(hash(name, "kotlin.${type.kind.className}"), type)
        for (type in COMPARED.filter(Representation::isFloating)) put(hash("ieee754equals", "kotlin.${type.kind.className}?"), type)
    }

    fun of(hash: Long): Representation? = operands[hash]

    private fun hash(name: String, type: String): Long = CityHash.of("$name($type;$type){}")
}
