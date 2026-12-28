package gg.sona.sora.klib

internal object ExpressionSchemas {
    fun define(catalog: SchemaCatalog) {
        defineExpressionUnions(catalog)
        defineStatements(catalog)
        defineBlocks(catalog)
        defineValues(catalog)
        defineControlFlow(catalog)
        defineOperators(catalog)
        defineErrors(catalog)
    }

    private fun defineExpressionUnions(catalog: SchemaCatalog) {
        catalog.add(Message.EXPRESSION) {
            case(1, Message.LEGACY_OPERATION)
            type(2)
            coordinates(global = 3, local = 4)
            OPERATIONS.forEachIndexed { index, message -> case(FIRST_OPERATION + index, message) }
        }
        catalog.add(Message.LEGACY_OPERATION) {
            LEGACY_OPERATIONS.forEachIndexed { index, message -> case(1 + index, message) }
        }
        catalog.add(Message.NULLABLE_EXPRESSION) {
            case(1, Message.EXPRESSION)
            absent(Message.MISSING)
        }
        catalog.add(Message.MISSING) {}
    }

    private fun defineStatements(catalog: SchemaCatalog) {
        catalog.add(Message.STATEMENT) {
            coordinates(global = 1, local = 8)
            case(2, Message.DECLARATION)
            case(3, Message.EXPRESSION)
            case(4, Message.BLOCK_BODY)
            case(5, Message.BRANCH)
            case(6, Message.CATCH)
            case(7, Message.SYNTHETIC_BODY)
        }
        catalog.add(Message.BLOCK_BODY) { children(1, Slot.STATEMENTS, Message.STATEMENT) }
        catalog.add(Message.BRANCH) {
            require(child(1, Slot.CONDITION, Message.EXPRESSION), child(2, Slot.VALUE, Message.EXPRESSION))
        }
        catalog.add(Message.CATCH) {
            require(child(1, Slot.CATCH_PARAMETER, Message.VARIABLE), child(2, Slot.VALUE, Message.EXPRESSION))
        }
        catalog.add(Message.SYNTHETIC_BODY) {
            require(enumeration(1, Slot.SYNTHETIC_KIND, first = 1, count = SyntheticBodyKind.entries.size))
        }
    }

    private fun defineBlocks(catalog: SchemaCatalog) {
        for (message in listOf(Message.BLOCK, Message.COMPOSITE)) {
            catalog.add(message) {
                children(1, Slot.STATEMENTS, Message.STATEMENT)
                int(2, Slot.ORIGIN)
            }
        }
        catalog.add(Message.RETURNABLE_BLOCK) {
            require(symbol(1, Slot.SYMBOL), merge(2, Message.BLOCK))
        }
        catalog.add(Message.INLINED_FUNCTION_BLOCK) {
            symbol(1, Slot.SYMBOL)
            child(2, Slot.FILE_ENTRY, Message.FILE_ENTRY)
            require(merge(3, Message.BLOCK), int(4, Slot.INLINED_START_OFFSET), int(5, Slot.INLINED_END_OFFSET))
            int(6, Slot.FILE_ENTRY_ID)
        }
    }

    private fun defineValues(catalog: SchemaCatalog) {
        catalog.add(Message.CONST) { ConstKind.entries.forEachIndexed { index, kind -> const(1 + index, kind) } }
        catalog.add(Message.GET_VALUE) {
            require(symbol(1, Slot.SYMBOL))
            int(2, Slot.ORIGIN)
        }
        catalog.add(Message.SET_VALUE) {
            require(symbol(1, Slot.SYMBOL), child(2, Slot.VALUE, Message.EXPRESSION))
            int(3, Slot.ORIGIN)
        }
        catalog.add(Message.FIELD_ACCESS) {
            require(symbol(1, Slot.SYMBOL))
            symbol(2, Slot.SUPER)
            child(3, Slot.RECEIVER, Message.EXPRESSION)
        }
        catalog.add(Message.GET_FIELD) {
            require(merge(1, Message.FIELD_ACCESS))
            int(2, Slot.ORIGIN)
        }
        catalog.add(Message.SET_FIELD) {
            require(merge(1, Message.FIELD_ACCESS), child(2, Slot.VALUE, Message.EXPRESSION))
            int(3, Slot.ORIGIN)
        }
        for (message in listOf(Message.GET_OBJECT, Message.GET_ENUM_VALUE, Message.INSTANCE_INITIALIZER_CALL)) {
            catalog.add(message) { require(symbol(1, Slot.SYMBOL)) }
        }
        catalog.add(Message.GET_CLASS) { require(child(1, Slot.VALUE, Message.EXPRESSION)) }
        catalog.add(Message.CLASS_REFERENCE) { require(symbol(1, Slot.SYMBOL), int(2, Slot.OPERAND_TYPE)) }
    }

    private fun defineControlFlow(catalog: SchemaCatalog) {
        catalog.add(Message.RETURN) { require(symbol(1, Slot.SYMBOL), child(2, Slot.VALUE, Message.EXPRESSION)) }
        catalog.add(Message.THROW) { require(child(1, Slot.VALUE, Message.EXPRESSION)) }
        for (message in listOf(Message.BREAK, Message.CONTINUE)) {
            catalog.add(message) {
                require(int(1, Slot.LOOP_ID))
                int(2, Slot.LABEL)
            }
        }
        catalog.add(Message.LOOP) {
            require(int(1, Slot.LOOP_ID), child(2, Slot.CONDITION, Message.EXPRESSION))
            int(3, Slot.LABEL)
            child(4, Slot.LOOP_BODY, Message.EXPRESSION)
            int(5, Slot.ORIGIN)
        }
        for (message in listOf(Message.WHILE, Message.DO_WHILE)) {
            catalog.add(message) { require(merge(1, Message.LOOP)) }
        }
        catalog.add(Message.WHEN) {
            children(1, Slot.BRANCHES, Message.STATEMENT)
            int(2, Slot.ORIGIN)
        }
        catalog.add(Message.TRY) {
            require(child(1, Slot.VALUE, Message.EXPRESSION))
            children(2, Slot.CATCHES, Message.STATEMENT)
            child(3, Slot.FINALLY, Message.EXPRESSION)
        }
    }

    private fun defineOperators(catalog: SchemaCatalog) {
        catalog.add(Message.TYPE_OPERATOR) {
            require(
                enumeration(1, Slot.OPERATOR, first = 1, count = TypeOperator.entries.size),
                int(2, Slot.OPERAND_TYPE),
                child(3, Slot.VALUE, Message.EXPRESSION),
            )
        }
        catalog.add(Message.VARARG) {
            require(int(1, Slot.OPERAND_TYPE))
            children(2, Slot.ELEMENTS, Message.VARARG_ELEMENT)
        }
        catalog.add(Message.VARARG_ELEMENT) {
            case(1, Message.EXPRESSION)
            case(2, Message.SPREAD)
        }
        catalog.add(Message.SPREAD) {
            require(child(1, Slot.VALUE, Message.EXPRESSION))
            coordinates(global = 2, local = 3)
        }
        catalog.add(Message.STRING_CONCATENATION) { children(1, Slot.ARGUMENTS, Message.EXPRESSION) }
        catalog.add(Message.DYNAMIC_MEMBER) {
            require(int(1, Slot.DESCRIPTION), child(2, Slot.RECEIVER, Message.EXPRESSION))
        }
        catalog.add(Message.DYNAMIC_OPERATOR) {
            require(
                enumeration(1, Slot.OPERATOR, first = 1, count = DynamicOperator.entries.size),
                child(2, Slot.RECEIVER, Message.EXPRESSION),
            )
            children(3, Slot.ARGUMENTS, Message.EXPRESSION)
        }
    }

    private fun defineErrors(catalog: SchemaCatalog) {
        catalog.add(Message.ERROR_EXPRESSION) { require(int(1, Slot.DESCRIPTION)) }
        catalog.add(Message.ERROR_CALL) {
            require(int(1, Slot.DESCRIPTION))
            child(2, Slot.RECEIVER, Message.EXPRESSION)
            children(3, Slot.ARGUMENTS, Message.EXPRESSION)
        }
    }

    private const val FIRST_OPERATION = 5

    private val OPERATIONS = listOf(
        Message.CONST, Message.GET_VALUE, Message.SET_VALUE, Message.CALL, Message.CONSTRUCTOR_CALL, Message.BLOCK,
        Message.RETURNABLE_BLOCK, Message.RETURN, Message.WHEN, Message.TYPE_OPERATOR, Message.GET_FIELD,
        Message.SET_FIELD, Message.GET_OBJECT, Message.GET_CLASS, Message.CLASS_REFERENCE, Message.GET_ENUM_VALUE,
        Message.COMPOSITE, Message.BREAK, Message.CONTINUE, Message.WHILE, Message.DO_WHILE,
        Message.DELEGATING_CONSTRUCTOR_CALL, Message.ENUM_CONSTRUCTOR_CALL, Message.INSTANCE_INITIALIZER_CALL,
        Message.STRING_CONCATENATION, Message.THROW, Message.TRY, Message.VARARG, Message.DYNAMIC_MEMBER,
        Message.DYNAMIC_OPERATOR, Message.LOCAL_DELEGATED_PROPERTY_REFERENCE, Message.FUNCTION_EXPRESSION,
        Message.ERROR_EXPRESSION, Message.ERROR_CALL, Message.FUNCTION_REFERENCE, Message.PROPERTY_REFERENCE,
        Message.RICH_FUNCTION_REFERENCE, Message.RICH_PROPERTY_REFERENCE, Message.INLINED_FUNCTION_BLOCK, Message.MISSING,
    )

    private val LEGACY_OPERATIONS = listOf(
        Message.BLOCK, Message.BREAK, Message.CALL, Message.CLASS_REFERENCE, Message.COMPOSITE, Message.CONST,
        Message.CONTINUE, Message.DELEGATING_CONSTRUCTOR_CALL, Message.DO_WHILE, Message.ENUM_CONSTRUCTOR_CALL,
        Message.FUNCTION_REFERENCE, Message.GET_CLASS, Message.GET_ENUM_VALUE, Message.GET_FIELD, Message.GET_OBJECT,
        Message.GET_VALUE, Message.INSTANCE_INITIALIZER_CALL, Message.PROPERTY_REFERENCE, Message.RETURN,
        Message.SET_FIELD, Message.SET_VALUE, Message.STRING_CONCATENATION, Message.THROW, Message.TRY,
        Message.TYPE_OPERATOR, Message.VARARG, Message.WHEN, Message.WHILE, Message.DYNAMIC_MEMBER,
        Message.DYNAMIC_OPERATOR, Message.LOCAL_DELEGATED_PROPERTY_REFERENCE, Message.CONSTRUCTOR_CALL,
        Message.FUNCTION_EXPRESSION, Message.ERROR_EXPRESSION, Message.ERROR_CALL, Message.RETURNABLE_BLOCK,
        Message.INLINED_FUNCTION_BLOCK, Message.RICH_FUNCTION_REFERENCE, Message.RICH_PROPERTY_REFERENCE,
    )
}
