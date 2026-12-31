package gg.sona.sora.lower.ownership

internal class Closings {
    private val refused = HashSet<Spot>()
    private val handed = HashSet<Spot>()
    private val partial = HashSet<Spot>()
    private val needed = LinkedHashSet<Spot>()
    private val reports = ArrayList<Pair<Spot, () -> Unit>>()
    private val reads = HashMap<Spot, MutableSet<Step.Read>>()
    private val moves = HashMap<Step.Read, MutableSet<Spot>>()
    private val refills = HashMap<Spot, MutableSet<Spot>>()
    private val replaced = HashSet<Spot>()
    private val values = HashMap<Pair<Spot, Spot>, MutableSet<Boolean>>()

    fun refuse(owner: Spot) {
        refused += owner
    }

    fun read(step: Step.Read) {
        if (step.spot != null) reads.getOrPut(step.spot, ::HashSet).add(step)
    }

    fun move(content: Content, owner: Spot) {
        val read = content.read ?: return refuse(owner)
        moves.getOrPut(read, ::HashSet).add(owner)
        if (read.variable !== content.variable) handed += owner
    }

    fun give(place: Spot, owner: Spot, isOwned: Boolean) {
        values.getOrPut(place to owner, ::HashSet).add(isOwned)
    }

    fun refill(place: Spot?, owner: Spot) {
        if (place == null) refuse(owner) else refills.getOrPut(place, ::HashSet).add(owner)
    }

    fun replace(place: Spot) {
        replaced += place
    }

    fun require(owner: Spot, isPartial: Boolean = false, report: (() -> Unit)? = null) {
        needed += owner
        if (isPartial) partial += owner
        if (report != null) reports += owner to report
    }

    fun resolve(): Decisions {
        for ((read, owners) in moves) {
            val isAmbiguous = owners.size > 1 || reads[read.spot].orEmpty().any { moves[it] != owners }
            if (isAmbiguous) refused += owners
        }
        for ((place, owned) in values) if (owned.size > 1) refused += place.second
        for (owners in refills.values) if (owners.size > 1) refused += owners
        refused += partial.filter { it in handed }
        for ((owner, report) in reports) if (owner in refused) report()
        val owners = needed - refused
        val moved = moves.entries.filter { it.value.first() in owners }.associate { checkNotNull(it.key.spot) to it.value.first() }
        val filled = values.entries.filter { it.key.second in owners && it.value.single() }.mapTo(HashSet()) { it.key.first }
        val refilled = refills.mapValues { it.value.first() }.filterValues { it in owners }
        return Decisions(owners, moved, filled, refilled, replaced)
    }
}
