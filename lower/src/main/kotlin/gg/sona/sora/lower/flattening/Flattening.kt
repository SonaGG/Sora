package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class Flattening(private val program: ProgramLowering, private val values: ValueFlow, private val constructions: Constructions, private val known: Int) {
    private val module = program.module
    private val contents = FlatContents(program, values, constructions)

    fun study(observed: ObservedTypes) {
        contents.find()
        if (!contents.isEmpty) contents.remove(observed.apply { find() }::contains)
    }

    fun run(): FlatSignatures {
        val signatures = FlatSignatures()
        if (contents.isEmpty) return signatures
        val nodes = FlatNodes()
        val fields = FlatFields(program, values, constructions, contents, nodes, known).find()
        FieldNesting(fields).limit()
        val callables = FlatCallables(program, values, contents, nodes, known)
        val results = callables.results()
        if (fields.isEmpty() && results.isEmpty()) return signatures
        val bodies = (0..<known).filter { !module.functions[it].isDeclaration && values.isReached(it) }
        val uses = bodies.map { index -> FlatUses(index, module.functions[index], nodes, fields, results, program.runtime).also { it.find(contents, callables.isFixed(index)) } }
        uses.forEach(FlatUses::follow)
        val layouts = decide(nodes, fields, results)
        layouts.apply()
        val plan = FlatPlan(nodes, contents, layouts, results.filterValues { !nodes.isKept(it.node) }.mapValues { it.value.content })
        for (function in module.functions) relocate(function, layouts)
        val flatteners = arrayOfNulls<FunctionFlattener>(known)
        program.parallelism.forEach(bodies.size) { flatteners[bodies[it]] = flatten(bodies[it], plan) }
        flatteners.forEachIndexed { index, flattener -> if (flattener != null) signatures.add(index, flattener.origins) }
        return signatures
    }

    private fun decide(nodes: FlatNodes, fields: Map<Int, FieldPlan>, results: Map<Int, ResultPlan>): FlatLayouts {
        val decisions = FlatDecisions(nodes, fields, results)
        while (true) {
            decisions.run()
            val layouts = FlatLayouts(program, constructions, fields.filterValues { !nodes.isKept(it.node) })
            val large = results.values.filter { !nodes.isKept(it.node) && !program.types.tuples.isReturnable(FlatLayouts.tuple(layouts.leavesOf(it.content))) }
            if (large.isEmpty()) return layouts
            large.forEach { nodes.keep(it.node) }
        }
    }

    private fun relocate(function: MirFunction, layouts: FlatLayouts) {
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.OFFSET -> layouts.moved(function.third[instruction])?.let { function.second[instruction] = it.offset }
            MirOp.CALL, MirOp.INVOKE -> if (function.first[instruction] == program.runtime.create) resize(function, function.second[instruction], layouts)
            else -> Unit
        }
    }

    private fun resize(function: MirFunction, arguments: Int, layouts: FlatLayouts) {
        val type = function.extra[arguments]
        val growth = if (function.op(type) == MirOp.GLOBAL_ADDRESS) layouts.growthOf(function.first[type]) else 0
        if (growth != 0) function.first[function.extra[arguments + 1]] += growth
    }

    private fun flatten(index: Int, plan: FlatPlan): FunctionFlattener? {
        val function = module.functions[index]
        if (!plan.isChanged(index, function)) return null
        return FunctionFlattener(index, function, plan, program.runtime).also { module.replace(index, it.rewrite()) }
    }
}
