package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.lower.ownership.Capture
import gg.sona.sora.lower.ownership.Site
import gg.sona.sora.lower.ownership.Variable

internal class LambdaScope {
    private val declared = HashSet<Variable>()
    private val captured = LinkedHashMap<Variable, Site>()

    val captures: List<Capture> get() = captured.map { (variable, site) -> Capture(variable, site) }

    fun declare(variable: Variable) {
        declared.add(variable)
    }

    fun read(variable: Variable, site: Site): Boolean {
        if (variable in declared) return false
        captured.putIfAbsent(variable, site)
        return true
    }
}
