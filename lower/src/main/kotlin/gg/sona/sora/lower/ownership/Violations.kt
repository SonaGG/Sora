package gg.sona.sora.lower.ownership

internal class Violations {
    private val found = LinkedHashMap<Pair<Site, Any>, String>()

    val closings = Closings()

    val isEmpty: Boolean get() = found.isEmpty()

    val messages: List<String> get() = found.entries.sortedWith(compareBy({ it.key.first.file }, { it.key.first.line }, { it.key.first.column }, { it.value })).map { it.value }

    fun reportTwice(site: Site, content: Content, variable: Variable?, function: String) {
        val value = content.loans.firstOrNull()?.describe() ?: "`${variable?.name}`"
        report(site, "passes $value to $function twice, although one of the uses is exclusive", advice = "Pass two different values, or copy one of them first.")
    }

    fun report(site: Site, text: String, notes: List<Pair<String, Site>> = emptyList(), advice: String, key: Any = text to notes) {
        if (site.isTrusted) return
        val origin = generateSequence(site, Site::caller).last()
        val place = origin to (if (origin == site) key else key to site)
        if (place in found) return
        val calls = generateSequence(site) { it.caller }.takeWhile { it != origin }.joinToString("") { "\n    in ${it.function} (${it.shortPosition})" }
        val details = notes.filter { (_, noted) -> noted != site }.joinToString("") { (note, noted) -> "\n    $note at ${noted.shortPosition}" }
        found[place] = "${origin.position}: ${origin.function} $text$details$calls\n    $advice"
    }
}
