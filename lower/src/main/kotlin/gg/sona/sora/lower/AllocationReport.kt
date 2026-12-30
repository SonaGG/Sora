package gg.sona.sora.lower

import gg.sona.sora.lower.manual.CollectorUses
import gg.sona.sora.lower.manual.MissingCollectorException
import gg.sona.sora.mir.MirModule

class AllocationReport internal constructor(private val module: MirModule, private val collects: Boolean) {
    private val callers = LinkedHashMap<Int, CallOrigin?>()
    private val sources = SourceFrames(module)
    private val refused = LinkedHashSet<AllocationSite>()

    internal val functions: Set<Int> get() = callers.keys

    internal fun add(function: Int, origin: CallOrigin?): Boolean {
        if (function in callers) return false
        callers[function] = origin
        return true
    }

    internal fun refuse(function: Int, instruction: Int, action: String) {
        refused += site(function, action, sources.at(module.functions[function], instruction))
    }

    fun failure(compiled: List<AllocationSite> = emptyList()): RejectedProgramException? {
        val sites = refused + compiled
        return when {
            sites.isEmpty() -> null
            collects -> ForbiddenAllocationException(sites.mapTo(LinkedHashSet(), AllocationSite::toString))
            else -> MissingCollectorException(CollectorUses(sites))
        }
    }

    fun site(function: String, action: String, frames: List<SourceFrame>): AllocationSite {
        val symbol = function.removePrefix(OUTLINED)
        val index = callers.keys.filter { isNamed(symbol, module.functions[it].name) }.maxByOrNull { module.functions[it].name.length }
        return if (index == null) AllocationSite(symbol, action, emptyList()) else site(index, action, frames)
    }

    private fun isNamed(symbol: String, name: String): Boolean =
        symbol.startsWith(name) && (symbol.length == name.length || symbol[name.length] in SUFFIXES)

    private fun site(function: Int, action: String, frames: List<SourceFrame>): AllocationSite {
        val path = ArrayList(frames)
        var current = function
        while (true) {
            val origin = callers[current] ?: break
            current = origin.function
            path += sources.at(module.functions[current], origin.call)
        }
        return AllocationSite(module.functions[current].name, action, path)
    }

    private companion object {
        const val OUTLINED = "grow:"
        const val SUFFIXES = "#."
    }
}
