package gg.sona.sora.lower.survey

import gg.sona.sora.lower.ExternalEffects
import gg.sona.sora.lower.FieldTable
import gg.sona.sora.lower.NativeBodies

internal object RuntimeEffects {
    private val BORROWING = listOf("Kotlin_String_", "Kotlin_Any_", "Kotlin_Array_", "Kotlin_TypeInfo_", "Kotlin_io_Console_")
    private val IDENTIFYING = setOf("Kotlin_Any_hashCode", "Kotlin_hashCode")

    fun isIdentifying(name: String): Boolean = name in IDENTIFYING

    fun isBorrowing(name: String): Boolean = name == NativeBodies.DEFAULT_TO_STRING || BORROWING.any(name::startsWith)

    fun apply(graph: EscapeGraph, name: String, arguments: IntArray, result: Int) {
        when {
            name in ExternalEffects.HARMLESS || name.startsWith("sora.") -> return
            name == "sora_copy_array" -> copy(graph, arguments[0], result)
            name == "sora_copy_elements" -> copy(graph, arguments[0], arguments[1])
            name == "Kotlin_Array_copyImpl" -> copy(graph, arguments[0], arguments[2])
            name == "Kotlin_Array_fillImpl" -> graph.store(arguments[0], FieldTable.ELEMENTS, arguments[3])
            isBorrowing(name) -> return
            else -> {
                for (argument in arguments) if (argument != EscapeSummary.NONE) graph.escape(argument)
                if (result != EscapeSummary.NONE) graph.escape(result)
            }
        }
    }

    private fun copy(graph: EscapeGraph, source: Int, target: Int) =
        graph.store(target, FieldTable.ELEMENTS, graph.content(source, FieldTable.ELEMENTS))
}
