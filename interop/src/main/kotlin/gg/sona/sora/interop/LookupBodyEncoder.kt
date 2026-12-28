package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind

internal class LookupBodyEncoder(private val tables: FileTables) {
    private val expressions = tables.expressions
    private val types = tables.types

    fun encode(function: Long, enumeration: ClassScope, valueType: Int, value: Long): Int {
        val int = types.of(KnownClasses.int)
        val array = types.of(TypeMetadata.of(KnownClasses.array, TypeMetadata.of(enumeration.name)), null)
        val entries = tables.local(SymbolKind.VARIABLE)
        val index = tables.local(SymbolKind.VARIABLE)
        val entry = tables.local(SymbolKind.VARIABLE)
        return expressions.blockBody { writer ->
            variable(writer, entries, "entries", array, 0) {
                expressions.call(writer, 3, array, EnumMembers.values(tables, enumeration)) {}
            }
            variable(writer, index, "index", int, IS_VARIABLE) { expressions.constant(writer, 3, 0) }
            expression(writer, KnownClasses.unit) {
                writer.message(24) {
                    writer.message(1) {
                        writer.int(1, 0)
                        condition(writer, index, entries, array)
                        writer.message(4) {
                            expressions.header(writer, types.of(KnownClasses.unit))
                            writer.message(10) {
                                variable(writer, entry, "entry", enumeration.type, 0) {
                                    expressions.call(writer, 3, enumeration.type, tables.external(ExternalFunction.ARRAY_GET)) {
                                        expressions.get(writer, 5, array, entries)
                                        expressions.get(writer, 5, int, index)
                                    }
                                }
                                comparison(writer, function, enumeration, entry, valueType, value)
                                increment(writer, index)
                            }
                        }
                    }
                }
            }
            expressions.statement(writer) {
                expressions.call(writer, 3, types.of(KnownClasses.nothing), tables.external(ExternalFunction.THROW_NULL_POINTER)) {}
            }
        }
    }

    private fun condition(writer: MessageWriter, index: Long, entries: Long, array: Int) {
        val int = types.of(KnownClasses.int)
        expressions.call(writer, 2, types.of(KnownClasses.boolean), tables.external(ExternalFunction.LESS)) {
            expressions.get(writer, 5, int, index)
            expressions.call(writer, 5, int, tables.external(ExternalFunction.ARRAY_SIZE)) {
                expressions.get(writer, 5, array, entries)
            }
        }
    }

    private fun comparison(writer: MessageWriter, function: Long, enumeration: ClassScope, entry: Long, valueType: Int, value: Long) {
        val boolean = types.of(KnownClasses.boolean)
        expression(writer, KnownClasses.unit) {
            writer.message(13) {
                writer.message(1) {
                    writer.message(5) {
                        expressions.call(writer, 1, boolean, tables.external(ExternalFunction.EQUALS)) {
                            expressions.call(writer, 5, valueType, EnumMembers.value(tables, enumeration)) {
                                expressions.get(writer, 5, enumeration.type, entry)
                            }
                            expressions.get(writer, 5, valueType, value)
                        }
                        expressions.returning(writer, 2, function) { expressions.get(writer, 2, enumeration.type, entry) }
                    }
                }
            }
        }
    }

    private fun increment(writer: MessageWriter, index: Long) {
        val int = types.of(KnownClasses.int)
        expression(writer, KnownClasses.unit) {
            writer.message(7) {
                writer.long(1, index)
                expressions.call(writer, 2, int, tables.external(ExternalFunction.INT_PLUS)) {
                    expressions.get(writer, 5, int, index)
                    expressions.constant(writer, 5, 1)
                }
            }
        }
    }

    private inline fun expression(writer: MessageWriter, type: ClassName, write: () -> Unit) = expressions.statement(writer) {
        writer.message(3) {
            expressions.header(writer, types.of(type))
            write()
        }
    }

    private inline fun variable(writer: MessageWriter, symbol: Long, name: String, type: Int, flags: Int, value: () -> Unit) =
        expressions.statement(writer) {
            writer.message(2) {
                writer.message(9) {
                    tables.base(writer, symbol, flags, origin = Origin.TEMPORARY)
                    writer.long(2, tables.nameAndType(name, type))
                    value()
                }
            }
        }

    private companion object {
        const val IS_VARIABLE = 2
    }
}
