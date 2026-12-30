package gg.sona.sora.lower.ownership

internal class Recorder(state: State) {
    private val outer = state.cells.keys.toSet()
    val uses = LinkedHashMap<Loan, Site>()
    val moved = LinkedHashMap<Cell, Site>()

    fun note(loan: Loan, access: Mode, site: Site) {
        if (loan.cell !in outer && loan.cell.parent !in outer) return
        uses.putIfAbsent(loan.copy(access = access), site)
    }

    fun move(cell: Cell, site: Site) {
        if (cell in outer) moved.putIfAbsent(cell, site)
    }
}
