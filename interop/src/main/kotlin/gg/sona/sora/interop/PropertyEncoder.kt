package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind

internal class PropertyEncoder(private val tables: FileTables, private val functions: FunctionEncoder) {
    private val signatures = tables.signatures
    private val types = tables.types
    private val expressions = tables.expressions

    fun encode(writer: MessageWriter, property: PropertyMetadata, packageName: String, owner: ClassScope?, coordinates: Int, enumValue: Long?): Int {
        val signature = signatures.member(packageName, owner?.name, property.name, tables.mangler.property(property))
        val getter = signatures.accessor(signature, Mangler.getterName(property.name), tables.mangler.getter(property))
        val type = types.of(property.type, null)
        tables.base(
            writer, Symbols.code(SymbolKind.PROPERTY, signature), property.flags and PROPERTY_MASK, property.annotations, coordinates = coordinates,
        )
        writer.int(2, tables.strings.of(property.name))
        val field = when {
            enumValue != null -> enumField(writer, property, signature, type, enumValue)
            property.value != null -> constantField(writer, property, signature, type, property.value, owner)
            else -> null
        }
        writer.message(4) {
            functions.accessor(writer, property, property.getter, getter, owner) { receiver ->
                body(property, Symbols.code(SymbolKind.FUNCTION, getter), field, type, receiver, owner)
            }
            if (enumValue != null) writer.message(2) { writer.varint(tables.external(ExternalFunction.ENUM_VALUE)) }
        }
        if (property.setter != null) {
            val setter = signatures.accessor(signature, Mangler.setterName(property.name), tables.mangler.setter(property, owner?.metadata))
            writer.message(5) { functions.accessor(writer, property, property.setter, setter, owner) { null } }
        }
        return signature
    }

    private fun body(property: PropertyMetadata, getter: Long, field: Long?, type: Int, receiver: Long?, owner: ClassScope?): Int? {
        if (field != null) return expressions.blockBody { writer ->
            expressions.statement(writer) {
                expressions.returning(writer, 3, getter) { expressions.getField(writer, 2, type, field, owner?.type ?: 0, receiver) }
            }
        }
        val enumeration = owner?.outer?.takeIf { owner.isEnumCompanion } ?: return null
        val entry = property.annotations.firstOrNull { it.type == KnownClasses.enumAlias }?.text("entryName") ?: return null
        return expressions.enumEntryReturn(getter, enumeration.type, signatures.entry(enumeration.name, entry))
    }

    private fun enumField(writer: MessageWriter, property: PropertyMetadata, signature: Int, type: Int, parameter: Long): Long {
        val initializer = expressions.parameter(type, parameter)
        return field(writer, property, signature, type, PRIVATE_FINAL, Origin.BACKING_FIELD, ExpressionEncoder.SYNTHETIC, initializer)
    }

    private fun constantField(
        writer: MessageWriter,
        property: PropertyMetadata,
        signature: Int,
        type: Int,
        value: ValueMetadata,
        owner: ClassScope?,
    ): Long {
        val flags = property.flags and VISIBILITY_MASK or
            (if (property.flags and IS_VARIABLE == 0) IS_FINAL else 0) or
            (if (property.flags and IS_EXTERNAL != 0) IS_EXTERNAL_FIELD else 0) or
            (if (owner == null) IS_STATIC else 0)
        return field(writer, property, signature, type, flags, Origin.STUB, 0, expressions.constant(value))
    }

    private fun field(
        writer: MessageWriter,
        property: PropertyMetadata,
        signature: Int,
        type: Int,
        flags: Int,
        origin: String,
        coordinates: Int,
        initializer: Int,
    ): Long {
        val symbol = Symbols.code(SymbolKind.FIELD, signatures.field(signature))
        writer.message(3) {
            tables.base(writer, symbol, flags, origin = origin, coordinates = coordinates)
            writer.long(2, tables.nameAndType(property.name, type))
            writer.int(3, initializer)
        }
        return symbol
    }

    private companion object {
        const val PROPERTY_MASK = 0x1DF3F
        const val VISIBILITY_MASK = 0xE
        const val IS_VARIABLE = 1 shl 8
        const val IS_EXTERNAL = 1 shl 14
        const val IS_FINAL = 1 shl 4
        const val IS_EXTERNAL_FIELD = 1 shl 5
        const val IS_STATIC = 1 shl 6
        const val PRIVATE_FINAL = (1 shl 1) or IS_FINAL
    }
}
