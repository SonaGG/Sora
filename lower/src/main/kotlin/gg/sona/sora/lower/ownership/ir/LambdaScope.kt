package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.lower.ownership.Capture
import gg.sona.sora.lower.ownership.Site
import gg.sona.sora.lower.ownership.Variable

internal class LambdaScope {
    private val declared = HashSet<Variable>()
    private val captured = LinkedHashMap<Variable, Capture>()

    val captures: List<Capture> get() = captured.values.toList()

    fun declare(variable: Variable) {
        declared.add(variable)
    }

    fun read(variable: Variable, site: Site, isHidden: Boolean = false): Boolean {
        if (variable in declared) return false
        val known = captured[variable]
        if (known == null || isHidden && !known.isHidden) captured[variable] = Capture(variable, known?.site ?: site, isHidden)
        return true
    }
}
