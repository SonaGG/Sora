package gg.sona.sora.lower

import gg.sona.sora.mir.MirModule

class AllocationReport internal constructor(private val module: MirModule) {
    private val callers = LinkedHashMap<Int, CallOrigin?>()
    private val sources = SourceFrames(module)

    internal val functions: Set<Int> get() = callers.keys

    internal fun add(function: Int, origin: CallOrigin?): Boolean {
        if (function in callers) return false
        callers[function] = origin
        return true
    }

    fun describe(function: String, action: String, frames: List<SourceFrame>): String {
        val symbol = function.removePrefix(OUTLINED)
        val index = callers.keys.filter { isNamed(symbol, module.functions[it].name) }.maxByOrNull { module.functions[it].name.length }
        return if (index == null) "$symbol must not allocate, but it $action" else describe(index, action, frames)
    }

    private fun isNamed(symbol: String, name: String): Boolean =
        symbol.startsWith(name) && (symbol.length == name.length || symbol[name.length] in SUFFIXES)

    internal fun describe(function: Int, instruction: Int, action: String): String =
        describe(function, action, sources.at(module.functions[function], instruction))

    private fun describe(function: Int, action: String, frames: List<SourceFrame>): String {
        val path = ArrayList(frames)
        var current = function
        while (true) {
            val origin = callers[current] ?: break
            current = origin.function
            path += sources.at(module.functions[current], origin.call)
        }
        val position = path.firstOrNull()?.let { "${it.position}: " }.orEmpty()
        val trace = path.joinToString("") { "\n    in ${it.name} (${it.position})" }
        return "$position${module.functions[current].name} must not allocate, but it $action$trace"
    }

    private companion object {
        const val OUTLINED = "grow:"
        const val SUFFIXES = "#."
    }
}
