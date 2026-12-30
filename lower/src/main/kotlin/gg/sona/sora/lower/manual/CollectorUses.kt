package gg.sona.sora.lower.manual

import gg.sona.sora.lower.AllocationSite
import gg.sona.sora.lower.SourceFrame

internal class CollectorUses(sites: Collection<AllocationSite>) {
    private val groups = sites.groupBy { site -> site.path.dropWhile(::isLibrary).ifEmpty { site.path } }.entries
        .sortedWith(compareBy({ it.key.firstOrNull()?.file.orEmpty() }, { it.key.firstOrNull()?.line ?: 0 }, { it.key.firstOrNull()?.column ?: 0 }))

    override fun toString(): String {
        val count = if (groups.size == 1) "1 place needs" else "${groups.size} places need"
        return groups.joinToString("\n", "$count a collector, but gc=noop leaves it out\n") { (path, sites) -> describe(path, sites) }
    }

    private fun describe(path: List<SourceFrame>, sites: List<AllocationSite>): String {
        val direct = sites.filter { it.path.size == path.size }
        val position = path.firstOrNull()?.let { "${it.position}: " }.orEmpty()
        val called = (sites - direct.toSet()).groupBy { it.path[it.path.size - path.size - 1].name }
        val actions = direct.map { it.action } + called.map { (name, inner) -> "calls $name, which ${joined(inner.map { it.action }.distinct())}" }
        val trace = path.joinToString("") { "\n    in ${it.name} (${it.position})" }
        val advice = sites.map { CollectorAdvice.of(it.action) }.distinct().joinToString("") { "\n    $it" }
        return "$position${actions.distinct().joinToString(" and ")}$trace$advice"
    }

    private fun joined(actions: List<String>): String {
        if (actions.size <= SHOWN) return actions.joinToString(" and ")
        return "${actions.take(SHOWN - 1).joinToString(", ")} and ${actions.size - SHOWN + 1} more things like that"
    }

    private fun isLibrary(frame: SourceFrame): Boolean = LIBRARIES.any(frame.name::startsWith)

    private companion object {
        const val SHOWN = 3
        val LIBRARIES = listOf("kotlin.", "kotlinx.cinterop.", "gg.sona.sora.")
    }
}
