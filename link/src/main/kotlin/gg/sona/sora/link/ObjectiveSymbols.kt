package gg.sona.sora.link

internal object ObjectiveSymbols {
    private val boxes = listOf("boolean", "char", "byte", "short", "int", "long", "float", "double", "ubyte", "ushort", "uint", "ulong")
    private val collections = listOf("list", "mutable_list", "set", "mutable_set", "map", "mutable_map")
    private val wrappers = listOf("object", "list", "mutable_list", "set", "map", "iterator", "weak_reference").map { "foreign_$it" }

    private val calls = listOf(
        "equals", "hash_code", "to_string", "collection_size", "collection_add", "collection_remove", "list_get", "list_set", "list_insert",
        "list_remove", "list_remove_last", "iterator_has_next", "iterator_next", "set_contains", "set_element", "set_iterator", "map_size",
        "map_contains_key", "map_get", "map_key_iterator", "map_set", "map_remove",
    )

    private val exported = listOf(
        "NSEnumeratorAsKIterator_done", "NSEnumeratorAsKIterator_setNext",
        "ObjCExport_ThrowCollectionConcurrentModification", "ObjCExport_ThrowCollectionTooLarge",
    ).map { "Kotlin_$it" }

    val names: List<String> = (boxes + collections + wrappers).map { "sora_${it}_type" } + calls.map { "sora_$it" } + exported
}
