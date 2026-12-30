package gg.sona.sora.lower

data class AllocationSite(val root: String, val action: String, val path: List<SourceFrame>) {
    override fun toString(): String {
        val position = path.firstOrNull()?.let { "${it.position}: " }.orEmpty()
        val trace = path.joinToString("") { "\n    in ${it.name} (${it.position})" }
        return "$position$root must not allocate, but it $action$trace"
    }
}
