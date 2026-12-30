package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.ExternalEffects
import gg.sona.sora.lower.Leaks
import gg.sona.sora.lower.NativeBodies
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.lower.survey.IdentityUse
import gg.sona.sora.lower.survey.RuntimeEffects
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import java.util.concurrent.ConcurrentHashMap

internal class ObservedTypes(
    private val program: ProgramLowering,
    private val values: ValueFlow,
    private val leaks: Leaks,
    private val dispatches: Map<Int, Map<Int, Int>>,
    private val known: Int,
) {
    private val functions = program.module.functions
    private val observed = ConcurrentHashMap.newKeySet<Int>()

    @Volatile
    private var includesLeaks = false
    private val receivers = HashMap<Int, HashSet<Int>>()

    operator fun contains(type: Int): Boolean = type in observed

    fun find() {
        for (targets in dispatches.values) for ((type, target) in targets) receivers.getOrPut(target, ::HashSet).add(type)
        program.parallelism.forEach(known) { index ->
            val function = functions[index]
            if (!function.isDeclaration && index !in dispatches && values.isReached(index)) read(index, function)
        }
    }

    private fun read(index: Int, function: MirFunction) {
        for (instruction in 0..<function.heads.size) when (function.op(instruction)) {
            MirOp.LOAD, MirOp.STORE, MirOp.OFFSET, MirOp.INDEX, MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.PHI, MirOp.SELECT -> Unit
            MirOp.RET, MirOp.TYPE_WORD, MirOp.PACK, MirOp.EXTRACT, MirOp.ATOMIC_EXCHANGE -> Unit
            MirOp.ICMP -> compare(index, function, instruction)
            MirOp.COMPARE_EXCHANGE -> observe(index, function, function.second[instruction])
            MirOp.CALL, MirOp.INVOKE -> call(index, function, instruction)
            MirOp.CALL_INDIRECT, MirOp.INVOKE_INDIRECT -> if (function.detail(instruction) != 0) function.forEachOperand(instruction) { observe(index, function, it) }
            else -> function.forEachOperand(instruction) { observe(index, function, it) }
        }
    }

    private fun compare(index: Int, function: MirFunction, comparison: Int) {
        val left = function.first[comparison]
        val right = function.second[comparison]
        if (!FlatUses.isReference(function.type(left)) || function.op(left) == MirOp.NULL || function.op(right) == MirOp.NULL) return
        val types = common(possible(index, function, left), possible(index, function, right))
        if (function.third[comparison] == SHORTCUT) types.filterTo(observed, ::holdsReferences) else observe(types)
    }

    private fun holdsReferences(type: Int): Boolean = program.fields.shape(type)?.all?.any { it.representation.isReference } != false

    private fun call(index: Int, function: MirFunction, call: Int) {
        val callee = function.first[call]
        val first = function.second[call]
        val targets = dispatches[callee]
        when {
            targets != null -> possible(index, function, function.extra[first]).filterTo(observed) { type -> targets[type]?.let(::isIdentifying) == true }
            isIdentifying(callee) || functions[callee].isDeclaration && !isHarmless(callee) ->
                repeat(function.third[call]) { observe(index, function, function.extra[first + it]) }
            else -> Unit
        }
    }

    private fun isIdentifying(function: Int): Boolean =
        functions[function].name.let { it == IdentityUse.DEFAULT_EQUALS || it == NativeBodies.DEFAULT_TO_STRING || RuntimeEffects.isIdentifying(it) }

    private fun isHarmless(function: Int): Boolean =
        functions[function].name.let { it in ExternalEffects.HARMLESS || it in PASSING || PREFIXES.any(it::startsWith) || PRIMITIVE_ARRAYS.matches(it) || RuntimeEffects.isBorrowing(it) }

    private fun observe(index: Int, function: MirFunction, value: Int) {
        if (value >= 0 && FlatUses.isReference(function.type(value))) observe(possible(index, function, value))
    }

    private fun observe(types: Collection<Int>) {
        if (types === leaks.types && includesLeaks) return
        observed.addAll(types)
        if (types === leaks.types) includesLeaks = true
    }

    private fun common(left: Collection<Int>, right: Collection<Int>): Collection<Int> = when {
        left === right -> left
        left === leaks.types -> right.filter { it in left }
        else -> left.filter { it in right }
    }

    private fun possible(index: Int, function: MirFunction, value: Int): Collection<Int> {
        val types = values.types(index, value)
        if (!types.isUnknown) return types.toList()
        val own = if (function.op(value) == MirOp.PARAM && function.first[value] == 0) receivers[index] else null
        return if (own == null) leaks.types else leaks.types.intersect(own)
    }

    companion object {
        const val SHORTCUT = -1
        private val PREFIXES = listOf("sora.", "Kotlin_StringBuilder_")
        private val PRIMITIVE_ARRAYS = Regex("Kotlin_[A-Za-z]+Array_(copy|fill)Impl")
        private val PASSING = setOf(
            "sora_copy_array",
            "sora_copy_elements",
            "sora_copy_flat_elements",
            "sora_throw",
            "sora_report_uncaught",
            "sora_common_frames",
            "sora_fill_boxes",
            "sora_set_thread_local",
            "Kotlin_getStackTraceStrings",
            "Kotlin_processUnhandledException",
            "Kotlin_native_internal_ref_createRetainedExternalRCRef",
        )
    }
}
