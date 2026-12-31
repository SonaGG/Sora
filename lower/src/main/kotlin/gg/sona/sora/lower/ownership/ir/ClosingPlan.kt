package gg.sona.sora.lower.ownership.ir

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.lower.SourceFile
import gg.sona.sora.lower.ownership.Decisions
import gg.sona.sora.lower.ownership.Spot

internal class ClosingPlan(private val closers: Map<Spot, Closer>, private val decisions: Decisions, private val replaced: Map<Spot, Closer> = emptyMap()) {
    val isEmpty: Boolean get() = closers.isEmpty()

    fun closer(source: SourceFile, symbol: Int): Closer? = if (isEmpty) null else closers[Spot(source, symbol)]

    fun movedBy(source: SourceFile, tree: IrTree, node: Int): Spot? = if (isEmpty) null else decisions.moves[spot(source, tree, node)]

    fun isFilled(source: SourceFile, symbol: Int): Boolean = Spot(source, symbol) in decisions.filled

    fun isFilled(source: SourceFile, tree: IrTree, node: Int): Boolean = spot(source, tree, node) in decisions.filled

    fun refilledBy(source: SourceFile, tree: IrTree, node: Int): Spot? = if (isEmpty) null else decisions.refills[spot(source, tree, node)]

    fun replacedBy(source: SourceFile, tree: IrTree, node: Int): Closer? = if (replaced.isEmpty()) null else replaced[spot(source, tree, node)]

    fun holder(source: SourceFile, tree: IrTree, call: Int, node: Int): Closer? = if (isEmpty) null else closers[held(source, tree, call, node)]

    companion object {
        val NONE = ClosingPlan(emptyMap(), Decisions(emptySet(), emptyMap(), emptySet(), emptyMap(), emptySet()))

        fun spot(source: SourceFile, tree: IrTree, node: Int) = Spot(source, tree[node, Slot.SYMBOL], tree[node, Slot.START_OFFSET])

        fun held(source: SourceFile, tree: IrTree, call: Int, node: Int) = Spot(source, tree[call, Slot.SYMBOL], tree[node, Slot.START_OFFSET])
    }
}
