package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException
import gg.sona.sora.klib.SymbolKind

internal class AnnotationEncoder(private val tables: FileTables) {
    fun write(writer: MessageWriter, annotation: AnnotationMetadata) {
        val shape = AnnotationShape.of(annotation)
        annotation.names.firstOrNull { it !in shape.names }?.let {
            throw MalformedKlibException("Annotation ${annotation.type} has no parameter $it")
        }
        writer.long(1, Symbols.code(SymbolKind.CONSTRUCTOR, tables.signatures.annotationConstructor(annotation.type, shape.description)))
        writer.int(2, 0)
        for (name in shape.names) {
            val value = annotation.argument(name)
            if (value != null) value(writer, 5, value) else tables.expressions.missing(writer, 5)
        }
    }

    fun value(writer: MessageWriter, field: Int, value: ValueMetadata, coordinates: Int = 0) =
        writer.message(field) { content(writer, value, coordinates) }

    fun content(writer: MessageWriter, value: ValueMetadata, coordinates: Int = 0) {
        val type = typeOf(value)
        tables.expressions.header(writer, type, coordinates)
        when (value.kind) {
            ValueKind.CLASS -> writer.message(19) {
                val operand = checkNotNull(value.type)
                writer.long(1, Symbols.code(SymbolKind.CLASS, tables.signatures.of(operand)))
                writer.int(2, tables.types.of(operand))
            }
            ValueKind.ENUM -> writer.message(20) {
                writer.long(1, Symbols.code(SymbolKind.ENUM_ENTRY, tables.signatures.entry(checkNotNull(value.type), checkNotNull(value.text))))
            }
            ValueKind.ANNOTATION -> writer.message(9) { write(writer, checkNotNull(value.annotation)) }
            ValueKind.ARRAY -> writer.message(32) {
                writer.int(1, tables.types.of(elementType(value), null))
                for (element in value.elements) writer.message(2) { value(writer, 1, element) }
            }
            else -> writer.message(5) { constant(writer, value) }
        }
    }

    private fun constant(writer: MessageWriter, value: ValueMetadata) = when (value.kind) {
        ValueKind.BOOLEAN -> writer.int(2, if (value.bits == 0L) 0 else 1)
        ValueKind.CHAR -> writer.int(3, value.bits.toInt() and 0xFFFF)
        ValueKind.BYTE -> writer.int(4, value.bits.toByte().toInt())
        ValueKind.SHORT -> writer.int(5, value.bits.toShort().toInt())
        ValueKind.INT -> writer.int(6, value.bits.toInt())
        ValueKind.LONG -> writer.long(7, value.bits)
        ValueKind.FLOAT -> writer.fixed32(8, value.bits.toInt())
        ValueKind.DOUBLE -> writer.fixed64(9, value.bits)
        ValueKind.STRING -> writer.int(10, tables.strings.of(checkNotNull(value.text)))
        else -> error("${value.kind} is not a constant")
    }

    private fun typeOf(value: ValueMetadata): Int = when (value.kind) {
        ValueKind.ARRAY -> tables.types.of(arrayOf(elementType(value)), null)
        else -> tables.types.of(elementTypeOf(value), null)
    }

    private fun elementType(value: ValueMetadata): TypeMetadata =
        value.elements.distinctBy { if (it.kind == ValueKind.CLASS) KnownClasses.classReference else simpleType(it) }
            .singleOrNull()?.let(::elementTypeOf) ?: TypeMetadata.of(KnownClasses.any)

    private fun elementTypeOf(value: ValueMetadata): TypeMetadata =
        if (value.kind == ValueKind.CLASS) CLASS_REFERENCE else TypeMetadata.of(simpleType(value))

    private fun simpleType(value: ValueMetadata): ClassName = when (value.kind) {
        ValueKind.ENUM -> checkNotNull(value.type)
        ValueKind.ANNOTATION -> checkNotNull(value.annotation).type
        ValueKind.CLASS, ValueKind.ARRAY -> error("${value.kind} has no simple type")
        else -> value.primitive
    }

    private fun arrayOf(element: TypeMetadata): TypeMetadata {
        val primitive = element.type?.takeIf { it in PRIMITIVES } ?: return TypeMetadata.of(KnownClasses.array, element)
        return TypeMetadata.of(ClassName("kotlin", "${primitive.relativeName}Array"))
    }

    private companion object {
        val CLASS_REFERENCE = TypeMetadata(
            KnownClasses.classReference, 0, isNullable = false, listOf(ArgumentMetadata(Projection.STAR, null)), emptyList(),
        )
        val PRIMITIVES = setOf(
            KnownClasses.boolean, KnownClasses.char, KnownClasses.byte, KnownClasses.short,
            KnownClasses.int, KnownClasses.long, KnownClasses.float, KnownClasses.double,
        )
    }
}
