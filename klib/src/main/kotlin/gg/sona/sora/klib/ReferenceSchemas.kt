package gg.sona.sora.klib

internal object ReferenceSchemas {
    fun define(catalog: SchemaCatalog) {
        defineFiles(catalog)
        defineTypes(catalog)
        defineSignatures(catalog)
        defineLocalSignatures(catalog)
    }

    private fun defineFiles(catalog: SchemaCatalog) {
        catalog.add(Message.FILE) {
            ints(1, Slot.DECLARATION_IDS)
            child(2, Slot.FILE_ENTRY, Message.FILE_ENTRY)
            ints(3, Slot.PACKAGE_NAME)
            children(4, Slot.ANNOTATIONS, Message.ANNOTATION)
            symbols(5, Slot.EXPORTED_SYMBOLS)
            int(7, Slot.FILE_ENTRY_ID)
        }
        catalog.add(Message.FILE_ENTRY) {
            text(1, Slot.FILE_NAME_TEXT)
            ints(2, Slot.LINE_STARTS)
            int(3, Slot.FIRST_RELEVANT_LINE, default = 0)
            int(4, Slot.FILE_NAME)
            deltas(5, Slot.LINE_STARTS)
        }
    }

    private fun defineTypes(catalog: SchemaCatalog) {
        catalog.add(Message.TYPE) {
            case(1, Message.LEGACY_SIMPLE_TYPE)
            case(2, Message.DYNAMIC_TYPE)
            case(3, Message.ERROR_TYPE)
            case(4, Message.DEFINITELY_NOT_NULL_TYPE)
            case(5, Message.SIMPLE_TYPE)
        }
        catalog.add(Message.LEGACY_SIMPLE_TYPE) {
            children(1, Slot.ANNOTATIONS, Message.ANNOTATION)
            require(symbol(2, Slot.SYMBOL), questionMark(3))
            ints(4, Slot.TYPE_PROJECTIONS)
        }
        catalog.add(Message.SIMPLE_TYPE) {
            children(1, Slot.ANNOTATIONS, Message.ANNOTATION)
            require(symbol(2, Slot.SYMBOL))
            enumeration(3, Slot.NULLABILITY, first = 0, count = Nullability.entries.size)
            default(Slot.NULLABILITY, Nullability.NOT_SPECIFIED.ordinal)
            ints(4, Slot.TYPE_PROJECTIONS)
        }
        catalog.add(Message.DEFINITELY_NOT_NULL_TYPE) { require(ints(1, Slot.INTERSECTED_TYPES)) }
        for (message in listOf(Message.DYNAMIC_TYPE, Message.ERROR_TYPE)) {
            catalog.add(message) { children(1, Slot.ANNOTATIONS, Message.ANNOTATION) }
        }
    }

    private fun defineSignatures(catalog: SchemaCatalog) {
        catalog.add(Message.SIGNATURE) {
            case(1, Message.COMMON_SIGNATURE)
            case(2, Message.FILE_LOCAL_SIGNATURE)
            case(3, Message.ACCESSOR_SIGNATURE)
            case(4, Message.SCOPE_LOCAL_SIGNATURE)
            case(5, Message.COMPOSITE_SIGNATURE)
            case(6, Message.LOCAL_SIGNATURE)
            case(7, Message.FILE_SIGNATURE)
        }
        catalog.add(Message.COMMON_SIGNATURE) {
            ints(1, Slot.PACKAGE_NAME)
            ints(2, Slot.DECLARATION_NAME)
            hash(3)
            int(4, Slot.FLAGS, default = 0)
            int(5, Slot.DEBUG_INFO)
            hash(6, Action.FIXED_HASH)
        }
        catalog.add(Message.ACCESSOR_SIGNATURE) {
            require(int(1, Slot.CONTAINER), int(2, Slot.ACCESSOR_NAME), hash(3))
            int(4, Slot.FLAGS, default = 0)
            int(5, Slot.DEBUG_INFO)
        }
    }

    private fun defineLocalSignatures(catalog: SchemaCatalog) {
        catalog.add(Message.FILE_LOCAL_SIGNATURE) { require(int(1, Slot.CONTAINER), hash(2)) }
        catalog.add(Message.SCOPE_LOCAL_SIGNATURE) { default(Slot.HAS_HASH, 0) }
        catalog.add(Message.COMPOSITE_SIGNATURE) { require(int(1, Slot.CONTAINER), int(2, Slot.INNER)) }
        catalog.add(Message.LOCAL_SIGNATURE) {
            ints(1, Slot.DECLARATION_NAME)
            hash(2)
        }
        catalog.add(Message.FILE_SIGNATURE) {}
    }
}
