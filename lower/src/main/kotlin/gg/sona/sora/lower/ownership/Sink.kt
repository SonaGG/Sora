package gg.sona.sora.lower.ownership

internal class Sink(private val walk: OwnershipWalk, val cell: Cell, private val departure: Departure, private val departed: Site? = null) {
    private val borrowed = LinkedHashSet<Loan>()
    private var isMoved = false
    private var plain: Content? = null
    private var isFresh = false

    var variable: Variable? = null
        private set
    var owner: Spot? = null
        private set
    var isTaken = false
        private set
    val isMixed: Boolean get() = isTaken && isFresh

    fun accept(content: Content, site: Site) {
        variable = content.variable
        val state = walk.state ?: return
        content.lambda?.let(walk.lambdas::escape)
        when {
            !content.isTracked -> {
                plain = content.copy(lambda = null)
                state.cells[cell] = Status.EMPTY
            }
            content.loans.all { it.isWhole && it.access == Mode.OWNED } -> {
                isMoved = true
                if (content.loans.any { it.cell.parent != null && it.cell.parent === walk.self && walk.self?.access == Mode.EXCLUSIVE }) isTaken = true else isFresh = true
                owner = content.loans.first().cell.owner
                state.cells[cell] = walk.moves.consume(content, departure, departed ?: site, cell)
            }
            else -> {
                walk.access.use(content, Mode.SHARED, site)
                borrowed += content.loans
                state.cells[cell] = Status.EMPTY
            }
        }
    }

    fun content(site: Site): Content {
        val state = walk.state ?: return Content.PLAIN
        if (borrowed.isEmpty() && (isMoved || cell.type.isOwned)) return Content.of(Loan.whole(cell))
        if (isMoved) walk.violations.report(site, "keeps ${cell.describe()}, which it owns on one path and only borrows on another", advice = "Handle the two cases in separate branches.")
        state.cells.remove(cell)
        return if (borrowed.isEmpty()) plain ?: Content.PLAIN else Content(borrowed.toList())
    }

    val ownsContent: Boolean get() = borrowed.isEmpty()

    val loans: List<Loan> get() = borrowed.toList()
}
