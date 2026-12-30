package gg.sona.sora.lower

import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot

internal data class InlineSite(val callee: Int, val start: Int, val end: Int) {
    companion object {
        fun of(tree: IrTree, call: Int) = InlineSite(tree[call, Slot.SYMBOL], tree[call, Slot.START_OFFSET], tree[call, Slot.END_OFFSET])
    }
}
