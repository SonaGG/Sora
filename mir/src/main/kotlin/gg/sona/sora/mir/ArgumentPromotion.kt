package gg.sona.sora.mir

class ArgumentPromotion(private val module: MirModule, private val facts: ParameterFacts) {
    private val table = ParameterTable(module)
    private val parameters = table.all
    private val harmless = HarmlessCalls(module)

    fun run() {
        module.functions.forEachIndexed { index, function -> if (!function.isDeclaration) ParameterScan(index, ControlFlow(function), table, facts, harmless).run() }
        prove()
        do {
            propagate()
        } while (parameters.count(::reject) > 0)
        selectUseful()
        module.functions.toList().forEachIndexed { index, function -> if (isAffected(index, function)) module.replace(index, SignatureRewriter(index, function, module, table).rewrite()) }
    }

    private fun prove() {
        do {
            val changed = parameters.count { parameter -> parameter.firstReceivers.count { parameter.proven.addAll(it.proven) } > 0 }
        } while (changed > 0)
    }

    private fun propagate() {
        do {
            val changed = parameters.count { parameter ->
                if (!parameter.isPromoted) return@count false
                val before = parameter.fields.size
                for (receiver in parameter.receivers) if (receiver.isPromoted) receiver.fields.forEach(parameter::add)
                parameter.fields.size > before
            }
        } while (changed > 0)
    }

    private fun reject(parameter: Parameter): Boolean {
        if (!parameter.isPromoted) return false
        val isPromotable = parameter.fields.size <= MOST_FIELDS && parameter.receivers.all { it.isPromoted } && parameter.fields.all { isLoadable(parameter, it.number) }
        if (!isPromotable) parameter.keep()
        return !isPromotable
    }

    private fun isLoadable(parameter: Parameter, field: Int): Boolean =
        facts.isPresent(parameter.function, parameter.position, field) || parameter.proven.any { it == field || facts.areTogether(it, field) }

    private fun selectUseful() {
        val local = LocalObjects(module, table, facts)
        val useful = HashSet<Parameter>()
        val pending = ArrayDeque<Parameter>()
        for (site in table.sites) if (isSeed(site.parameter) && local.isLocal(site.caller, site.argument) && useful.add(site.parameter)) pending.add(site.parameter)
        while (pending.isNotEmpty()) for (receiver in pending.removeFirst().receivers) if (useful.add(receiver)) pending.add(receiver)
        for (parameter in parameters) if (parameter !in useful) parameter.keep()
    }

    private fun isSeed(parameter: Parameter): Boolean = parameter.isPromoted && module.functions[parameter.function].heads.size > LARGEST_INLINED

    private fun isAffected(index: Int, function: MirFunction): Boolean = table.isChanged(index) || (0..<function.heads.size).any {
        val op = function.op(it)
        (op == MirOp.CALL || op == MirOp.INVOKE) && table.isChanged(function.first[it])
    }

    private companion object {
        const val MOST_FIELDS = 4
        const val LARGEST_INLINED = 12
    }
}
