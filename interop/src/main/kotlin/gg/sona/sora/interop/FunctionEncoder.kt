package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SyntheticBodyKind

internal class FunctionEncoder(private val tables: FileTables) {
    private val strings = tables.strings
    private val signatures = tables.signatures
    private val types = tables.types
    private val constructorBodies = ConstructorBodyEncoder(tables)
    private val lookupBody = LookupBodyEncoder(tables)

    fun function(writer: MessageWriter, function: FunctionMetadata, packageName: String, owner: ClassScope?, coordinates: Int): Int {
        val parameters = TypeParameters.of(function.typeParameters)
        val description = tables.mangler.function(function, owner?.metadata, parameters)
        val signature = signatures.member(packageName, owner?.name, function.name, description)
        parameters?.declare(signatures, signature)
        val symbol = Symbols.code(SymbolKind.FUNCTION, signature)
        writer.message(1) {
            tables.base(writer, symbol, function.flags and FUNCTION_MASK, function.annotations, coordinates = coordinates)
            writer.long(2, tables.nameAndType(function.name, types.of(function.returnType, parameters)))
            parameters?.let { typeParameters(writer, it) }
            if (owner != null) receiver(writer, owner)
            function.receiver?.let { extensionReceiver(writer, it, parameters) }
            val values = LongArray(function.parameters.size) { parameter(writer, function.parameters[it], parameters) }
            val enumeration = owner?.outer
            if (owner?.isEnumCompanion == true && enumeration != null && function.name == "byValue") {
                writer.int(7, lookupBody.encode(symbol, enumeration, types.of(function.parameters[0].type, null), values[0]))
            }
        }
        return signature
    }

    fun constructor(writer: MessageWriter, constructor: ConstructorMetadata, owner: ClassScope): LongArray {
        val symbol = Symbols.code(SymbolKind.CONSTRUCTOR, signature(constructor, owner))
        val flags = constructor.flags and CONSTRUCTOR_MASK or (if (constructor.isPrimary) IS_PRIMARY else 0)
        val values = LongArray(constructor.parameters.size)
        writer.message(1) {
            tables.base(writer, symbol, flags, constructor.annotations)
            writer.long(2, tables.nameAndType("<init>", owner.type))
            for (index in values.indices) values[index] = parameter(writer, constructor.parameters[index], null)
            constructorBodies.encode(constructor, values, owner)?.let { writer.int(7, it) }
        }
        return values
    }

    fun signature(constructor: ConstructorMetadata, owner: ClassScope): Int =
        signatures.member(owner.name.packageName, owner.name, "<init>", tables.mangler.constructor(constructor, owner.metadata))

    fun accessor(
        writer: MessageWriter,
        property: PropertyMetadata,
        accessor: AccessorMetadata,
        signature: Int,
        owner: ClassScope?,
        body: (receiver: Long?) -> Int?,
    ) {
        val isSetter = accessor === property.setter
        val name = if (isSetter) Mangler.setterName(property.name) else Mangler.getterName(property.name)
        val propertyType = types.of(property.type, null)
        writer.message(1) {
            tables.base(writer, Symbols.code(SymbolKind.FUNCTION, signature), accessorFlags(accessor, property), accessor.annotations)
            writer.long(2, tables.nameAndType(name, if (isSetter) types.of(KnownClasses.unit) else propertyType))
            val receiver = owner?.let { receiver(writer, it) }
            property.receiver?.let { extensionReceiver(writer, it, null) }
            if (isSetter) writer.message(6) { value(writer, tables.local(SymbolKind.VALUE_PARAMETER), "value", propertyType) }
            body(receiver)?.let { writer.int(7, it) }
        }
    }

    fun special(writer: MessageWriter, symbol: Long, name: String, type: Int, kind: SyntheticBodyKind) = writer.message(1) {
        tables.base(writer, symbol, PUBLIC, origin = Origin.ENUM_MEMBER)
        writer.long(2, tables.nameAndType(name, type))
        if (kind == SyntheticBodyKind.ENUM_VALUEOF) writer.message(6) {
            value(writer, tables.local(SymbolKind.VALUE_PARAMETER), "value", types.of(KnownClasses.string), origin = Origin.DEFINED)
        }
        writer.int(7, tables.expressions.synthetic(kind))
    }

    fun thisReceiver(writer: MessageWriter, field: Int, owner: ClassScope): Long {
        val symbol = tables.local(SymbolKind.VALUE_PARAMETER)
        writer.message(field) { value(writer, symbol, "<this>", owner.type, origin = Origin.RECEIVER) }
        return symbol
    }

    private fun receiver(writer: MessageWriter, owner: ClassScope): Long = thisReceiver(writer, 4, owner)

    private fun extensionReceiver(writer: MessageWriter, receiver: ReceiverMetadata, parameters: TypeParameters?) = writer.message(5) {
        val symbol = tables.local(SymbolKind.VALUE_PARAMETER)
        value(writer, symbol, "<receiver>", types.of(receiver.type, parameters), annotations = receiver.annotations)
    }

    private fun parameter(writer: MessageWriter, parameter: ParameterMetadata, parameters: TypeParameters?): Long {
        val symbol = tables.local(SymbolKind.VALUE_PARAMETER)
        writer.message(6) {
            value(writer, symbol, parameter.name, types.of(parameter.type, parameters), parameter.flags, parameter.annotations)
            parameter.elementType?.let { writer.int(3, types.of(it, parameters)) }
            if (parameter.flags and HAS_DEFAULT != 0) writer.int(4, tables.expressions.defaultStub(parameter.name))
        }
        return symbol
    }

    private fun value(
        writer: MessageWriter,
        symbol: Long,
        name: String,
        type: Int,
        flags: Int = 0,
        annotations: List<AnnotationMetadata> = emptyList(),
        origin: String = Origin.STUB,
    ) {
        tables.base(writer, symbol, flags and PARAMETER_MASK, annotations, origin)
        writer.long(2, tables.nameAndType(name, type))
    }

    private fun typeParameters(writer: MessageWriter, parameters: TypeParameters) = parameters.list.forEachIndexed { index, parameter ->
        writer.message(3) {
            tables.base(writer, parameters.symbols[index], parameter.flags, parameter.annotations)
            writer.int(2, strings.of(parameter.name))
            if (parameter.bounds.isNotEmpty()) {
                val bounds = parameter.bounds.map { types.of(it, parameters) }
                writer.message(3) { bounds.forEach { writer.varint(it.toLong()) } }
            }
        }
    }

    private fun accessorFlags(accessor: AccessorMetadata, property: PropertyMetadata): Int =
        accessor.flags and ACCESSOR_MASK or
            (accessor.flags ushr 7 and 1 shl 12) or
            (accessor.flags ushr 8 and 1 shl 10) or
            (property.flags ushr 16 and 1 shl 14)

    private companion object {
        const val PUBLIC = 6
        const val FUNCTION_MASK = 0x7F3F
        const val CONSTRUCTOR_MASK = 0xF
        const val IS_PRIMARY = 1 shl 15
        const val ACCESSOR_MASK = 0x3F
        const val PARAMETER_MASK = 0xF
        const val HAS_DEFAULT = 2
    }
}
