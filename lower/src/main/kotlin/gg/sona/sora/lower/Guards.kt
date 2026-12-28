package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class Guards(private val program: ProgramLowering) {
    fun of(target: Declaration, base: Declaration): List<Guard> =
        if (target === base) emptyList() else guards(target, target.parameters.drop(1), base, Barrier.of(base, program.resolver))

    fun of(closure: ClassInfo, base: Declaration): List<Guard> {
        val function = closure.function?.takeIf { it.kind == NodeKind.FUNCTION && it !in closure.closure?.methods.orEmpty() } ?: return emptyList()
        return guards(function, function.parameters.drop(checkNotNull(closure.closure).boundCount), base, null)
    }

    private fun guards(target: Declaration, parameters: List<Int>, base: Declaration, barrier: Barrier?): List<Guard> {
        if (barrier == null && !program.checksCasts || base[Slot.DISPATCH_RECEIVER] == IrTree.NONE) return emptyList()
        return base.parameters.drop(1).zip(parameters).mapIndexedNotNull { index, (declared, actual) ->
            if (program.types.ofParameter(base, declared) != Representation.REFERENCE) return@mapIndexedNotNull null
            val expected = bounds(target, actual)
            val provided = bounds(base, declared)
            val missing = program.bounds.missing(provided, expected)
            val rejectsNull = barrier != null && provided.acceptsNull && !expected.acceptsNull
            if (missing.isEmpty() && !rejectsNull) null
            else Guard(index + 1, Bounds(missing, expected.acceptsNull || barrier == null), barrier)
        }
    }

    private fun bounds(function: Declaration, parameter: Int): Bounds =
        program.bounds.of(function.scope, function.tree[parameter, Slot.TYPE], function)
}
