package gg.sona.sora.lower.ownership

internal sealed class Frame {
    class Target(val label: Label, val depth: Int, val sink: Sink?, val arrive: (Content, Site) -> Unit = { _, _ -> }) : Frame() {
        var state: State? = null
        var content: Content? = null
    }

    class Guard(val finalizer: Step?) : Frame() {
        var interrupted: State? = null
        val thrown = LinkedHashMap<Site, Pair<State, Set<String>>>()

        fun interrupt(state: State) {
            interrupted = State.join(interrupted, state.copy())
        }

        fun raise(site: Site, state: State, types: Set<String>) {
            thrown.merge(site, state.copy() to types) { left, right -> (left.first or right.first) to left.second }
        }
    }
}
