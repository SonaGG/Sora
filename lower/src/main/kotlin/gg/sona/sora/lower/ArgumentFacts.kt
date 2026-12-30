package gg.sona.sora.lower

import gg.sona.sora.lower.flattening.FlatSignatures
import gg.sona.sora.mir.ParameterFacts

internal class ArgumentFacts(
    private val values: ValueFlow,
    private val constructions: Constructions,
    private val fields: FieldTable,
    private val runtime: RuntimeSymbols,
    selectors: Collection<Selector>,
    private val signatures: FlatSignatures,
) : ParameterFacts {
    private val dispatched = selectors.flatMapTo(HashSet()) { it.targets.values }

    override fun isConstant(field: Int): Boolean = constructions.stability(field) == Constructions.CONSTRUCTED

    override fun isPresent(function: Int, position: Int, field: Int): Boolean {
        val origin = signatures.originOf(function, position)
        if (origin == FlatSignatures.NONE || origin == 0 && function in dispatched || !values.isNeverNull(function, origin)) return false
        val types = values.types(function, origin)
        return !types.isUnknown && types.toList().all { type -> fields.shape(type)?.all?.any { it.number == field } == true }
    }

    override fun areTogether(first: Int, second: Int): Boolean = fields.areTogether(first, second)

    override fun isCreator(function: Int): Boolean = function == runtime.create || function == runtime.allocate

    override fun isBarrier(function: Int): Boolean = function == runtime.remember
}
