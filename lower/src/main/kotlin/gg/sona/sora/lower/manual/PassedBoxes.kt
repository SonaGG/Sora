package gg.sona.sora.lower.manual

import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.Representation
import gg.sona.sora.lower.Signature

internal class PassedBoxes(private val program: ProgramLowering) {
    private val functions = HashMap<Representation, Int>()
    private val owned = HashMap<Int, Int>()
    private val bridges = HashMap<Int, Pair<Signature, Signature>>()
    private val guarded = HashSet<Int>()

    fun function(representation: Representation): Int = functions.getOrPut(representation) {
        create("box", representation, isOwned = false).also { owned[it] = create("own", representation, isOwned = true) }
    }

    fun ownedOf(function: Int): Int? = owned[function]

    fun isOwned(function: Int): Boolean = owned.containsValue(function)

    fun addBridge(function: Int, expected: Signature, actual: Signature, isGuarded: Boolean) {
        if (isGuarded) guarded += function
        bridges[function] = expected to actual
    }

    fun takes(function: Int, position: Int): Boolean =
        function !in guarded && bridges[function]?.let { (expected, actual) -> isUnboxing(expected.parameters[position], actual.parameters[position]) } == true

    fun returns(function: Int): Boolean = bridges[function]?.let { (expected, actual) -> isUnboxing(expected.result, actual.result) } == true

    fun isUnboxing(from: Representation, to: Representation): Boolean =
        !program.collects && from == Representation.REFERENCE && (to.isPrimitive || to.isTuple) && !to.isNullable

    private fun create(prefix: String, representation: Representation, isOwned: Boolean): Int {
        val type = program.classes.box(representation)
        return program.lowered("$prefix:${type.layout.name}", Signature(listOf(representation), Representation.REFERENCE), program.resolver.classNamed("kotlin", "Any").scope, isShared = true) {
            thunks.box(representation, isOwned)
        }
    }
}
