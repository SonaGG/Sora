package gg.sona.sora.lower

internal class ByteAccess private constructor(val element: Representation, val isStore: Boolean) {
    companion object {
        private val elements = mapOf(
            "Char" to Representation.CHAR,
            "Short" to Representation.SHORT,
            "Int" to Representation.INT,
            "Long" to Representation.LONG,
            "Float" to Representation.FLOAT,
            "Double" to Representation.DOUBLE,
        )

        private val byName = buildMap {
            for ([name, element] in elements) {
                put("Kotlin_ByteArray_get${name}At", ByteAccess(element, isStore = false))
                put("Kotlin_ByteArray_set${name}At", ByteAccess(element, isStore = true))
            }
        }

        fun of(name: String): ByteAccess? = byName[name]
    }
}
