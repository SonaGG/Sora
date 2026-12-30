package gg.sona.sora.lower

import gg.sona.sora.lower.survey.RuntimeEffects

internal class ExternalEffects(private val graph: FlowGraph, private val watch: (AccessSite) -> Unit) {
    fun apply(name: String, arguments: IntArray) {
        when (name) {
            in HARMLESS, "sora.hold" -> Unit
            "sora_copy_elements" -> copy(arguments[0], arguments[1])
            "Kotlin_Array_copyImpl", "sora_copy_flat_elements" -> copy(arguments[0], arguments[2])
            "Kotlin_Array_fillImpl" -> watch(AccessSite(arguments[0], FieldTable.ELEMENTS, arguments[3], isStore = true))
            else -> for (argument in arguments) graph.connect(argument, if (RuntimeEffects.isBorrowing(name)) graph.borrowed else graph.unknown)
        }
    }

    fun copy(source: Int, target: Int) {
        val content = graph.node()
        watch(AccessSite(source, FieldTable.ELEMENTS, content, isStore = false))
        watch(AccessSite(target, FieldTable.ELEMENTS, content, isStore = true))
    }

    companion object {
        val HARMLESS = setOf("sora_remember", "sora_clear_flat_elements", "sora_remember_element", "sora_describe", "sora_cast_message")
    }
}
