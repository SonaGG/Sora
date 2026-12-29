package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind

internal class ObjectiveRequirements(private val program: ProgramLowering) {
    var convertsObjects = false
        private set
    private var convertsCollections = false
    private var holdsWeakly = false

    private val utilities: SourceFile by lazy { program.resolver.classNamed(INTERNAL, "NSArrayAsKList").source }

    private val functions: Map<String, Declaration> by lazy {
        (0..<utilities.file.declarationCount).map(utilities::declaration).filter { it.kind == NodeKind.FUNCTION }.associateBy { it.simpleName }
    }

    fun use(external: String) {
        if (external.startsWith(PREFIX) || external in CONVERTING) convertObjects()
        if (external == WEAK_REFERENCE) holdsWeakly = true
        if (holdsWeakly && convertsObjects) export("kotlinx.cinterop", "ObjCWeakReferenceImpl", "sora_foreign_weak_reference_type")
    }

    fun convertObjects() {
        if (convertsObjects) return
        convertsObjects = true
        export("kotlinx.cinterop", "ForeignObjCObject", "sora_foreign_object_type")
        for (name in BOXES) export("kotlin", name, "sora_${name.lowercase()}_type")
        for ((symbol, function) in OBJECT_CALLS) export(symbol, function)
        program.require("Kotlin_processUnhandledException")
        program.require("Kotlin_terminateWithUnhandledException")
        program.runtimeCalls.export("sora_describe_exception")
        program.throwers.export("sora_throw_out_of_memory_error")
        if (holdsWeakly) use(WEAK_REFERENCE)
    }

    fun convertCollections() {
        if (convertsCollections) return
        convertsCollections = true
        convertObjects()
        for ((name, symbol) in COLLECTIONS) program.classes.export(program.resolver.classNamed("kotlin.collections", name), symbol)
        program.classes.needsInstances = true
        for ((name, symbol) in WRAPPERS) export(INTERNAL, name, symbol)
        for ((symbol, function) in COLLECTION_CALLS) export(symbol, function)
        for (name in THROWERS) program.runtimeCalls.export(name, functions.getValue(name), catches = false)
        for (function in program.resolver.classNamed(INTERNAL, "NSEnumeratorAsKIterator").functions) {
            if (function.simpleName.startsWith(ITERATOR_CALL)) program.runtimeCalls.export(function.simpleName, function, catches = false)
        }
        program.throwers.export("sora_throw_index_out_of_bounds_exception")
    }

    private fun export(packageName: String, name: String, symbol: String) {
        program.classes.of(program.resolver.classNamed(packageName, name)).symbol = symbol
    }

    private fun export(symbol: String, function: String) = program.runtimeCalls.export(symbol, functions.getValue(function), catches = true)

    private companion object {
        const val INTERNAL = "kotlin.native.internal"
        const val PREFIX = "sora_objc_"
        const val WEAK_REFERENCE = "Konan_getWeakReferenceImpl"
        const val ITERATOR_CALL = "Kotlin_NSEnumeratorAsKIterator_"
        val CONVERTING = setOf(
            "Kotlin_Interop_refFromObjC", "Kotlin_Interop_refToObjC", "Kotlin_Interop_CreateObjCObjectHolder",
            "Kotlin_Interop_createKotlinObjectHolder", "Kotlin_Interop_unwrapKotlinObjectHolder",
        )
        val BOXES = listOf("Boolean", "Char", "Byte", "Short", "Int", "Long", "Float", "Double", "UByte", "UShort", "UInt", "ULong")
        val THROWERS = listOf("Kotlin_ObjCExport_ThrowCollectionTooLarge", "Kotlin_ObjCExport_ThrowCollectionConcurrentModification")
        val OBJECT_CALLS = listOf(
            "sora_equals" to "Kotlin_equals",
            "sora_hash_code" to "Kotlin_hashCode",
            "sora_to_string" to "Kotlin_toString",
        )
        val COLLECTIONS = listOf(
            "List" to "sora_list_type",
            "MutableList" to "sora_mutable_list_type",
            "Set" to "sora_set_type",
            "MutableSet" to "sora_mutable_set_type",
            "Map" to "sora_map_type",
            "MutableMap" to "sora_mutable_map_type",
        )
        val WRAPPERS = listOf(
            "NSArrayAsKList" to "sora_foreign_list_type",
            "NSMutableArrayAsKMutableList" to "sora_foreign_mutable_list_type",
            "NSSetAsKSet" to "sora_foreign_set_type",
            "NSDictionaryAsKMap" to "sora_foreign_map_type",
            "NSEnumeratorAsKIterator" to "sora_foreign_iterator_type",
        )
        val COLLECTION_CALLS = listOf(
            "sora_collection_size" to "Kotlin_Collection_getSize",
            "sora_collection_add" to "Kotlin_MutableCollection_addObject",
            "sora_collection_remove" to "Kotlin_MutableCollection_removeObject",
            "sora_list_get" to "Kotlin_List_get",
            "sora_list_insert" to "Kotlin_MutableList_addObjectAtIndex",
            "sora_list_remove" to "Kotlin_MutableList_removeObjectAtIndex",
            "sora_list_remove_last" to "Kotlin_MutableList_removeLastObject",
            "sora_list_set" to "Kotlin_MutableList_setObject",
            "sora_iterator_has_next" to "Kotlin_Iterator_hasNext",
            "sora_iterator_next" to "Kotlin_Iterator_next",
            "sora_set_contains" to "Kotlin_Set_contains",
            "sora_set_element" to "Kotlin_Set_getElement",
            "sora_set_iterator" to "Kotlin_Set_iterator",
            "sora_map_size" to "Kotlin_Map_getSize",
            "sora_map_contains_key" to "Kotlin_Map_containsKey",
            "sora_map_get" to "Kotlin_Map_get",
            "sora_map_key_iterator" to "Kotlin_Map_keyIterator",
            "sora_map_set" to "Kotlin_MutableMap_set",
            "sora_map_remove" to "Kotlin_MutableMap_remove",
        )
    }
}
