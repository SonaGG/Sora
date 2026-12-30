package composition

import androidx.compose.runtime.AbstractApplier

class ElementApplier(root: Element) : AbstractApplier<Element>(root) {
    override fun insertTopDown(index: Int, instance: Element) = Unit

    override fun insertBottomUp(index: Int, instance: Element) = current.children.add(index, instance)

    override fun remove(index: Int, count: Int) = current.children.remove(index, count)

    override fun move(from: Int, to: Int, count: Int) = current.children.move(from, to, count)

    override fun onClear() = root.children.clear()
}
