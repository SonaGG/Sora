package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SyntheticBodyKind

internal class ExpressionEncoder(private val tables: FileTables) {
    fun header(writer: MessageWriter, type: Int, coordinates: Int = 0) {
        writer.int(2, type)
        if (coordinates != 0) writer.int(4, coordinates)
    }

    fun missing(writer: MessageWriter, field: Int) = writer.message(field) { writer.message(44) {} }

    fun get(writer: MessageWriter, field: Int, type: Int, symbol: Long) = writer.message(field) { getContent(writer, type, symbol) }

    fun getContent(writer: MessageWriter, type: Int, symbol: Long, coordinates: Int = 0) {
        header(writer, type, coordinates)
        writer.message(6) { writer.long(1, symbol) }
    }

    fun constant(writer: MessageWriter, field: Int, value: Int) = writer.message(field) {
        header(writer, tables.types.of(KnownClasses.int))
        writer.message(5) { writer.int(6, value) }
    }

    fun getField(writer: MessageWriter, field: Int, type: Int, symbol: Long, receiverType: Int, receiver: Long?) = writer.message(field) {
        header(writer, type)
        writer.message(15) {
            writer.message(1) {
                writer.long(1, symbol)
                if (receiver != null) get(writer, 3, receiverType, receiver)
            }
        }
    }

    inline fun call(writer: MessageWriter, field: Int, type: Int, symbol: Long, arguments: () -> Unit) = writer.message(field) {
        header(writer, type)
        writer.message(8) {
            writer.long(1, symbol)
            arguments()
        }
    }

    inline fun returning(writer: MessageWriter, field: Int, function: Long, value: () -> Unit) = writer.message(field) {
        header(writer, tables.types.of(KnownClasses.nothing))
        writer.message(12) {
            writer.long(1, function)
            value()
        }
    }

    inline fun blockBody(write: (MessageWriter) -> Unit): Int {
        val writer = tables.bodies.writer
        writer.message(4) { write(writer) }
        writer.int(8, SYNTHETIC)
        return tables.bodies.commit()
    }

    inline fun statement(writer: MessageWriter, write: () -> Unit) = writer.message(1, write)

    fun synthetic(kind: SyntheticBodyKind): Int {
        val writer = tables.bodies.writer
        writer.message(7) { writer.int(1, kind.ordinal + 1) }
        writer.int(8, SYNTHETIC)
        return tables.bodies.commit()
    }

    fun constant(value: ValueMetadata, coordinates: Int = 0): Int {
        tables.annotations.content(tables.bodies.writer, value, coordinates)
        return tables.bodies.commit()
    }

    fun parameter(type: Int, symbol: Long): Int {
        getContent(tables.bodies.writer, type, symbol)
        return tables.bodies.commit()
    }

    fun defaultStub(parameter: String): Int {
        val writer = tables.bodies.writer
        header(writer, tables.types.of(KnownClasses.nothing))
        writer.message(37) { writer.int(1, tables.strings.of("Stub expression for default value of $parameter")) }
        return tables.bodies.commit()
    }

    fun enumEntry(constructor: Long, value: ValueMetadata): Int {
        val writer = tables.bodies.writer
        header(writer, tables.types.of(KnownClasses.unit), SYNTHETIC)
        writer.message(27) {
            writer.long(1, constructor)
            tables.annotations.value(writer, 3, value)
        }
        return tables.bodies.commit()
    }

    fun enumEntryReturn(function: Long, type: Int, entry: Int): Int = blockBody { writer ->
        statement(writer) {
            returning(writer, 3, function) {
                writer.message(2) {
                    header(writer, type)
                    writer.message(20) { writer.long(1, Symbols.code(SymbolKind.ENUM_ENTRY, entry)) }
                }
            }
        }
    }

    companion object {
        const val SYNTHETIC = 1
    }
}
