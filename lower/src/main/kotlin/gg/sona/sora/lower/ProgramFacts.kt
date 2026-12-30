package gg.sona.sora.lower

import gg.sona.sora.lower.flattening.FlatSignatures
import gg.sona.sora.lower.flattening.Flattening
import gg.sona.sora.lower.flattening.ObservedTypes
import gg.sona.sora.mir.ArgumentPromotion
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.KnownTypes
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ProgramFacts(private val program: ProgramLowering, private val usesFields: Boolean) {
    private val module: MirModule = program.module
    private val selectors = program.dispatch.all
    private val targets = selectors.associate { selector -> selector.index to selector.targets.mapKeys { it.key.typeInfo } }
    private val byIndex = selectors.associateBy { it.index }
    private val tests = program.typeTests.matches()
    private val constructions = if (usesFields) Constructions(module, program.fields, program.runtime, program.initialized, selectors) else null
    private val leaks = if (usesFields && program.collects) Leaks() else null
    private val values = ValueFlow(program, constructions?.let { it::isMissing }, leaks)

    fun apply(main: Int?): AllocationReport? {
        constructions?.analyze()
        if (leaks != null) NativeTypes(program).addTo(leaks)
        val known = module.functions.size
        program.survey?.measure("flow", values::run) ?: values.run()
        if (constructions != null) program.survey?.run(program, constructions, targets)
        val flattening = constructions?.takeIf { program.collects }?.let { Flattening(program, values, it, known) }
        flattening?.study(ObservedTypes(program, values, checkNotNull(leaks), targets, known))
        for ((index, function) in module.functions.take(known).withIndex()) {
            if (function.isDeclaration || index in targets) continue
            if (usesFields && !values.isReached(index) && !program.passedBoxes.isOwned(index)) module.replace(index, function.emptied()) else rewrite(index, function)
        }
        program.survey?.finish()
        val allocations = AllocationCheck(program, values, targets).run(main)
        val signatures = flattening?.run() ?: FlatSignatures()
        program.parallelism.forEach(module.functions.size) { KnownTypes.erase(module.functions[it]) }
        if (constructions != null) ArgumentPromotion(module, ArgumentFacts(values, constructions, program.fields, program.runtime, selectors, signatures)).run()
        return allocations
    }

    private fun rewrite(index: Int, function: MirFunction) {
        val isReached = values.isReached(index)
        for (instruction in 0..<function.heads.size) {
            when (function.op(instruction)) {
                MirOp.LOAD -> if (constructions != null) keepStable(function, instruction, constructions)
                MirOp.CALL, MirOp.INVOKE -> if (isReached) call(index, function, instruction)
                MirOp.ICMP -> if (isReached && usesFields) compare(index, function, instruction)
                else -> Unit
            }
        }
    }

    private fun keepStable(function: MirFunction, load: Int, constructions: Constructions) {
        val address = function.first[load]
        if (function.op(address) != MirOp.OFFSET || function.third[address] == 0 || function.detail(load) and MemoryFlag.VOLATILE.mask != 0) return
        function.keepStable(load, constructions.stability(function.third[address]))
    }

    private fun call(index: Int, function: MirFunction, call: Int) {
        val callee = function.first[call]
        val matches = if (usesFields) tests[callee] else null
        val targets = targets[callee]
        if (matches == null && targets == null) return
        val types = values.types(index, function.extra[function.second[call]])
        if (types.isUnknown || types.isEmpty) return
        val candidates = types.toList()
        if (targets != null) {
            val reached = candidates.mapTo(HashSet(), targets::get)
            val target = reached.singleOrNull() ?: if (usesFields && null !in reached) program.dispatch.among(byIndex.getValue(callee), candidates) else null
            if (target != null) function.redirect(call, target)
        } else if (matches != null) {
            val count = candidates.count { it in matches }
            if (count == 0 || count == candidates.size) function.fold(call, count > 0)
        }
    }

    private fun compare(index: Int, function: MirFunction, comparison: Int) {
        val left = function.first[comparison]
        val right = function.second[comparison]
        if (function.op(right) != MirOp.NULL || function.type(right) != MirType.REF) return
        val isEquality = when (IntPredicate.entries[function.detail(comparison)]) {
            IntPredicate.EQ -> true
            IntPredicate.NE -> false
            else -> return
        }
        if (values.isNeverNull(index, left)) function.fold(comparison, !isEquality)
        else if (values.isAlwaysNull(index, left)) function.fold(comparison, isEquality)
    }
}
