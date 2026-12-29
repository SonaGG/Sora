package gg.sona.sora.klib

internal object CallSchemas {
    fun define(catalog: SchemaCatalog) {
        defineLegacyAccess(catalog)
        defineCalls(catalog)
        defineCallableReferences(catalog)
        defineRichReferences(catalog)
    }

    private fun defineLegacyAccess(catalog: SchemaCatalog) {
        catalog.add(Message.LEGACY_MEMBER_ACCESS) {
            optionalChildren(1, Slot.ARGUMENTS, Message.EXPRESSION)
            optionalChildren(2, Slot.ARGUMENTS, Message.EXPRESSION)
            optionalChildren(3, Slot.ARGUMENTS, Message.NULLABLE_EXPRESSION)
            ints(4, Slot.TYPE_ARGUMENTS)
            optionalChildren(6, Slot.ARGUMENTS, Message.NULLABLE_EXPRESSION)
        }
    }

    private fun defineCalls(catalog: SchemaCatalog) {
        catalog.add(Message.CALL) {
            require(symbol(1, Slot.SYMBOL))
            merge(2, Message.LEGACY_MEMBER_ACCESS)
            symbol(3, Slot.SUPER)
            int(4, Slot.ORIGIN)
            arguments(values = 5, types = 6)
        }
        for (message in listOf(Message.CONSTRUCTOR_CALL, Message.ANNOTATION)) {
            catalog.add(message) {
                require(symbol(1, Slot.SYMBOL), int(2, Slot.CONSTRUCTOR_TYPE_ARGUMENT_COUNT))
                merge(3, Message.LEGACY_MEMBER_ACCESS)
                int(4, Slot.ORIGIN)
                arguments(values = 5, types = 6)
                if (message == Message.ANNOTATION) coordinates(global = 0, local = 7)
            }
        }
        for (message in listOf(Message.DELEGATING_CONSTRUCTOR_CALL, Message.ENUM_CONSTRUCTOR_CALL)) {
            catalog.add(message) {
                require(symbol(1, Slot.SYMBOL))
                merge(2, Message.LEGACY_MEMBER_ACCESS)
                arguments(values = 3, types = 4)
            }
        }
    }

    private fun defineCallableReferences(catalog: SchemaCatalog) {
        catalog.add(Message.FUNCTION_REFERENCE) {
            require(symbol(1, Slot.SYMBOL))
            int(2, Slot.ORIGIN)
            merge(3, Message.LEGACY_MEMBER_ACCESS)
            symbol(4, Slot.REFLECTION_TARGET)
            arguments(values = 5, types = 6)
        }
        catalog.add(Message.PROPERTY_REFERENCE) {
            symbol(1, Slot.FIELD)
            symbol(2, Slot.GETTER)
            symbol(3, Slot.SETTER)
            int(4, Slot.ORIGIN)
            merge(5, Message.LEGACY_MEMBER_ACCESS)
            require(symbol(6, Slot.SYMBOL))
            arguments(values = 7, types = 8)
        }
        catalog.add(Message.LOCAL_DELEGATED_PROPERTY_REFERENCE) {
            symbol(1, Slot.DELEGATE)
            symbol(2, Slot.GETTER)
            symbol(3, Slot.SETTER)
            require(symbol(4, Slot.SYMBOL))
            int(5, Slot.ORIGIN)
        }
    }

    private fun defineRichReferences(catalog: SchemaCatalog) {
        catalog.add(Message.RICH_FUNCTION_REFERENCE) {
            children(1, Slot.ARGUMENTS, Message.EXPRESSION)
            symbol(2, Slot.REFLECTION_TARGET)
            require(symbol(3, Slot.SYMBOL), child(4, Slot.INVOKE_FUNCTION, Message.FUNCTION))
            int(5, Slot.REFERENCE_FLAGS, default = 0)
            int(6, Slot.ORIGIN)
        }
        catalog.add(Message.RICH_PROPERTY_REFERENCE) {
            children(1, Slot.ARGUMENTS, Message.EXPRESSION)
            symbol(2, Slot.REFLECTION_TARGET)
            require(child(3, Slot.GETTER_FUNCTION, Message.FUNCTION))
            child(4, Slot.SETTER_FUNCTION, Message.FUNCTION)
            int(5, Slot.ORIGIN)
        }
        catalog.add(Message.FUNCTION_EXPRESSION) {
            require(child(1, Slot.INVOKE_FUNCTION, Message.FUNCTION), int(2, Slot.ORIGIN))
            for (slot in listOf(Slot.SYMBOL, Slot.ARGUMENTS, Slot.ARGUMENTS + 1, Slot.REFLECTION_TARGET)) default(slot, IrTree.NONE)
            default(Slot.REFERENCE_FLAGS, 0)
        }
    }

    private fun SchemaBuilder.arguments(values: Int, types: Int) {
        optionalChildren(values, Slot.ARGUMENTS, Message.EXPRESSION)
        ints(types, Slot.TYPE_ARGUMENTS)
    }
}
