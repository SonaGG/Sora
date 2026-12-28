package gg.sona.sora.klib

internal object DeclarationSchemas {
    fun define(catalog: SchemaCatalog) {
        defineBases(catalog)
        defineFunctions(catalog)
        defineClasses(catalog)
        defineProperties(catalog)
        defineVariables(catalog)
    }

    private fun defineBases(catalog: SchemaCatalog) {
        catalog.add(Message.DECLARATION) {
            DECLARATIONS.forEachIndexed { index, message -> case(1 + index, message) }
        }
        catalog.add(Message.DECLARATION_BASE) {
            require(symbol(1, Slot.SYMBOL), int(2, Slot.ORIGIN))
            coordinates(global = 3, local = 6)
            int(4, Slot.FLAGS, default = 0)
            children(5, Slot.ANNOTATIONS, Message.ANNOTATION)
        }
        catalog.add(Message.FUNCTION_BASE) {
            base(Message.DECLARATION_BASE)
            require(nameAndType(2))
            children(3, Slot.TYPE_PARAMETERS, Message.TYPE_PARAMETER)
            child(4, Slot.DISPATCH_RECEIVER, Message.VALUE_PARAMETER)
            child(5, Slot.EXTENSION_RECEIVER, Message.VALUE_PARAMETER)
            children(6, Slot.PARAMETERS, Message.VALUE_PARAMETER)
            int(7, Slot.BODY)
            children(9, Slot.CONTEXT_PARAMETERS, Message.VALUE_PARAMETER)
            symbol(10, Slot.COMPANION_EXTENSION_CLASS)
        }
    }

    private fun defineFunctions(catalog: SchemaCatalog) {
        catalog.add(Message.FUNCTION) {
            base(Message.FUNCTION_BASE)
            symbols(2, Slot.OVERRIDDEN)
            int(3, Slot.PREPARED_FILE_ENTRY_ID)
        }
        catalog.add(Message.CONSTRUCTOR) { base(Message.FUNCTION_BASE) }
        catalog.add(Message.ANONYMOUS_INITIALIZER) {
            base(Message.DECLARATION_BASE)
            require(int(2, Slot.BODY))
        }
    }

    private fun defineClasses(catalog: SchemaCatalog) {
        catalog.add(Message.CLASS) {
            base(Message.DECLARATION_BASE)
            require(int(2, Slot.NAME))
            child(3, Slot.THIS_RECEIVER, Message.VALUE_PARAMETER)
            children(4, Slot.TYPE_PARAMETERS, Message.TYPE_PARAMETER)
            children(5, Slot.DECLARATIONS, Message.DECLARATION)
            ints(6, Slot.SUPER_TYPES)
            merge(7, Message.INLINE_CLASS_REPRESENTATION)
            symbols(8, Slot.SEALED_SUBCLASSES)
        }
        catalog.add(Message.INLINE_CLASS_REPRESENTATION) {
            require(int(1, Slot.UNDERLYING_NAME), int(2, Slot.UNDERLYING_TYPE))
        }
        catalog.add(Message.ENUM_ENTRY) {
            base(Message.DECLARATION_BASE)
            require(int(2, Slot.NAME))
            int(3, Slot.INITIALIZER)
            child(4, Slot.CORRESPONDING_CLASS, Message.CLASS)
        }
        catalog.add(Message.TYPE_ALIAS) {
            base(Message.DECLARATION_BASE)
            require(nameAndType(2))
            children(3, Slot.TYPE_PARAMETERS, Message.TYPE_PARAMETER)
        }
        catalog.add(Message.TYPE_PARAMETER) {
            base(Message.DECLARATION_BASE)
            require(int(2, Slot.NAME))
            ints(3, Slot.SUPER_TYPES)
        }
    }

    private fun defineProperties(catalog: SchemaCatalog) {
        catalog.add(Message.PROPERTY) {
            base(Message.DECLARATION_BASE)
            require(int(2, Slot.NAME))
            child(3, Slot.BACKING_FIELD, Message.FIELD)
            accessors()
        }
        catalog.add(Message.LOCAL_DELEGATED_PROPERTY) {
            base(Message.DECLARATION_BASE)
            require(nameAndType(2))
            child(3, Slot.DELEGATE_VARIABLE, Message.VARIABLE)
            accessors()
        }
        catalog.add(Message.FIELD) {
            base(Message.DECLARATION_BASE)
            require(nameAndType(2))
            int(3, Slot.INITIALIZER)
        }
    }

    private fun defineVariables(catalog: SchemaCatalog) {
        catalog.add(Message.VARIABLE) {
            base(Message.DECLARATION_BASE)
            require(nameAndType(2))
            child(3, Slot.INITIAL_VALUE, Message.EXPRESSION)
        }
        catalog.add(Message.VALUE_PARAMETER) {
            base(Message.DECLARATION_BASE)
            require(nameAndType(2))
            int(3, Slot.VARARG_ELEMENT_TYPE)
            int(4, Slot.INITIALIZER)
        }
    }

    private fun SchemaBuilder.accessors() {
        child(4, Slot.GETTER_FUNCTION, Message.FUNCTION)
        child(5, Slot.SETTER_FUNCTION, Message.FUNCTION)
    }

    private val DECLARATIONS = listOf(
        Message.ANONYMOUS_INITIALIZER, Message.CLASS, Message.CONSTRUCTOR, Message.ENUM_ENTRY, Message.FIELD,
        Message.FUNCTION, Message.PROPERTY, Message.TYPE_PARAMETER, Message.VARIABLE, Message.VALUE_PARAMETER,
        Message.LOCAL_DELEGATED_PROPERTY, Message.TYPE_ALIAS,
    )
}
