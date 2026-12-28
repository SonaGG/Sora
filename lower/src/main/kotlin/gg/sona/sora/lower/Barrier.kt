package gg.sona.sora.lower

internal enum class Barrier(private vararg val functions: String) {
    FALSE("Collection.contains", "MutableCollection.remove", "Map.containsKey", "Map.containsValue"),
    NULL("Map.get", "MutableMap.remove"),
    INDEX("List.indexOf", "List.lastIndexOf");

    companion object {
        private val all = entries.flatMap { barrier -> barrier.functions.map { "kotlin.collections/$it" to barrier } }.toMap()

        fun of(function: Declaration, resolver: Resolver): Barrier? =
            all[function.name] ?: resolver.overridden(function).firstNotNullOfOrNull { of(it, resolver) }
    }
}
