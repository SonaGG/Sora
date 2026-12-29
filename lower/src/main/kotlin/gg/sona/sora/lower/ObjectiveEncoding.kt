package gg.sona.sora.lower

internal object ObjectiveEncoding {
    fun of(block: ForeignSignature): String = of(block.result) + "@?" + block.parameters.joinToString("", transform = ::of)

    fun ofAction(parameterCount: Int): String = "v@:" + "@".repeat(parameterCount)

    private fun of(type: ForeignType): String = when (type.kind) {
        ForeignKind.OBJECT -> "@"
        ForeignKind.BLOCK -> "@?"
        ForeignKind.STRUCTURE -> "{?}"
        ForeignKind.REFERENCE, ForeignKind.TEXT, ForeignKind.WIDE_TEXT -> "^v"
        ForeignKind.VALUE, ForeignKind.ENUMERATION -> of(type.representation)
    }

    private fun of(representation: Representation): String {
        val isSigned = representation.isPlain
        return when (representation.kind) {
            ValueKind.BOOLEAN -> "B"
            ValueKind.CHAR -> "S"
            ValueKind.BYTE -> if (isSigned) "c" else "C"
            ValueKind.SHORT -> if (isSigned) "s" else "S"
            ValueKind.INT -> if (isSigned) "i" else "I"
            ValueKind.LONG -> if (isSigned) "q" else "Q"
            ValueKind.FLOAT -> "f"
            ValueKind.DOUBLE -> "d"
            ValueKind.UNIT, ValueKind.NOTHING -> "v"
            else -> "^v"
        }
    }
}
