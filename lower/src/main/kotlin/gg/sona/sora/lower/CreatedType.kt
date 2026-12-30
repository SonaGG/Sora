package gg.sona.sora.lower

object CreatedType {
    private const val PREFIX = "type:"
    private val SPECIAL = mapOf("closure:" to "a lambda", "frame:" to "the state of a suspending function")

    fun describe(global: String): String {
        val name = global.removePrefix(PREFIX)
        return SPECIAL.entries.firstOrNull { name.startsWith(it.key) }?.value ?: name.substringBefore('#')
    }
}
