package gg.sona.sora.klib

internal object NodeReferences {
    private val DECLARATIONS = NodeKind.ANONYMOUS_INITIALIZER..NodeKind.TYPE_ALIAS
    private val EXPRESSIONS = NodeKind.BLOCK..NodeKind.MISSING
    private val LABELED = setOf(NodeKind.BREAK, NodeKind.CONTINUE, NodeKind.WHILE, NodeKind.DO_WHILE)
    private val DESCRIBED = setOf(NodeKind.DYNAMIC_MEMBER, NodeKind.ERROR_EXPRESSION, NodeKind.ERROR_CALL)
    private val WITH_OPERAND = setOf(NodeKind.CLASS_REFERENCE, NodeKind.TYPE_OPERATOR, NodeKind.VARARG)
    private val WITH_TYPE_ARGUMENTS = setOf(
        NodeKind.CALL, NodeKind.CONSTRUCTOR_CALL, NodeKind.DELEGATING_CONSTRUCTOR_CALL, NodeKind.ENUM_CONSTRUCTOR_CALL,
        NodeKind.FUNCTION_REFERENCE, NodeKind.PROPERTY_REFERENCE, NodeKind.ANNOTATION,
    )

    private val VALUES = setOf(SymbolKind.VALUE_PARAMETER, SymbolKind.RECEIVER_PARAMETER, SymbolKind.VARIABLE)
    private val FIELDS = setOf(SymbolKind.FIELD, SymbolKind.STANDALONE_FIELD)

    val expectedSymbols: Map<NodeKind, Set<SymbolKind>> = mapOf(
        NodeKind.CALL to setOf(SymbolKind.FUNCTION),
        NodeKind.CONSTRUCTOR_CALL to setOf(SymbolKind.CONSTRUCTOR),
        NodeKind.DELEGATING_CONSTRUCTOR_CALL to setOf(SymbolKind.CONSTRUCTOR),
        NodeKind.ENUM_CONSTRUCTOR_CALL to setOf(SymbolKind.CONSTRUCTOR),
        NodeKind.ANNOTATION to setOf(SymbolKind.CONSTRUCTOR),
        NodeKind.GET_VALUE to VALUES,
        NodeKind.SET_VALUE to VALUES,
        NodeKind.GET_FIELD to FIELDS,
        NodeKind.SET_FIELD to FIELDS,
        NodeKind.GET_OBJECT to setOf(SymbolKind.CLASS),
        NodeKind.GET_ENUM_VALUE to setOf(SymbolKind.ENUM_ENTRY),
        NodeKind.PROPERTY_REFERENCE to setOf(SymbolKind.PROPERTY),
        NodeKind.RETURNABLE_BLOCK to setOf(SymbolKind.RETURNABLE_BLOCK),
        NodeKind.CLASS to setOf(SymbolKind.CLASS),
        NodeKind.CONSTRUCTOR to setOf(SymbolKind.CONSTRUCTOR),
        NodeKind.FUNCTION to setOf(SymbolKind.FUNCTION),
        NodeKind.PROPERTY to setOf(SymbolKind.PROPERTY),
        NodeKind.FIELD to FIELDS,
        NodeKind.SIMPLE_TYPE to setOf(SymbolKind.CLASS, SymbolKind.TYPE_PARAMETER),
    )

    val children: Array<IntArray> = slots(Action.CHILD)
    val childLists: Array<IntArray> = slots(Action.CHILDREN, Action.OPTIONAL_CHILDREN)
    val symbols: Array<IntArray> = slots(Action.SYMBOL)
    val symbolLists: Array<IntArray> = slots(Action.SYMBOLS)

    val strings: Array<IntArray> = table { kind ->
        listOfNotNull(
            Slot.ORIGIN.takeIf { kind in EXPRESSIONS || kind in DECLARATIONS || kind == NodeKind.ANNOTATION },
            Slot.LABEL.takeIf { kind in LABELED },
            Slot.DESCRIPTION.takeIf { kind in DESCRIBED },
            Slot.NAME.takeIf { kind in DECLARATIONS && kind != NodeKind.ANONYMOUS_INITIALIZER },
            Slot.UNDERLYING_NAME.takeIf { kind == NodeKind.CLASS },
            Slot.FILE_NAME.takeIf { kind == NodeKind.FILE_ENTRY },
            Slot.ACCESSOR_NAME.takeIf { kind == NodeKind.ACCESSOR_SIGNATURE },
        )
    }

    val types: Array<IntArray> = table { kind ->
        listOfNotNull(
            Slot.TYPE,
            Slot.OPERAND_TYPE.takeIf { kind in WITH_OPERAND },
            Slot.VARARG_ELEMENT_TYPE.takeIf { kind == NodeKind.VALUE_PARAMETER },
            Slot.UNDERLYING_TYPE.takeIf { kind == NodeKind.CLASS },
        )
    }

    val typeLists: Array<IntArray> = table { kind ->
        listOfNotNull(
            Slot.TYPE_ARGUMENTS.takeIf { kind in WITH_TYPE_ARGUMENTS },
            Slot.SUPER_TYPES.takeIf { kind == NodeKind.CLASS || kind == NodeKind.TYPE_PARAMETER },
            Slot.INTERSECTED_TYPES.takeIf { kind == NodeKind.DEFINITELY_NOT_NULL_TYPE },
        )
    }

    private fun table(select: (NodeKind) -> List<Int>) = Array(NodeKind.entries.size) { ordinal ->
        val width = Message.entries.filter { it.kind?.ordinal == ordinal }.maxOf { Schemas[it].template.size }
        select(NodeKind.entries[ordinal]).filter { it < width }.toIntArray()
    }

    private fun slots(vararg actions: Int): Array<IntArray> = table { kind ->
        Message.entries.filter { it.kind == kind }.flatMap { rules(Schemas[it]) }
            .filter { Rule.action(it) in actions }.map(Rule::slot).distinct()
    }

    private fun rules(schema: Schema): List<Int> = (1..<Long.SIZE_BITS).map(schema::rule).flatMap {
        if (Rule.action(it) == Action.MERGE) rules(Schemas[Rule.target(it)]) else listOf(it)
    }
}
