package gg.sona.sora.lower

internal object RuntimeRequirements {
    private val table: Map<String, List<String>> by lazy {
        val text = RuntimeRequirements::class.java.getResource("/runtime-requirements.txt")?.readText().orEmpty()
        text.lines().filter(String::isNotBlank).map { it.trim().split(' ') }.associate { it.first() to it.drop(1) }
    }

    fun of(external: String): List<String> = table[external].orEmpty()
}
