package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind
import gg.sona.sora.klib.SyntheticBodyKind

internal class EnumMembers(private val tables: FileTables, private val functions: FunctionEncoder) {
    private val types = tables.types

    fun encode(writer: MessageWriter, enumeration: ClassScope) {
        val type = TypeMetadata.of(enumeration.name)
        writer.message(MEMBER) {
            writer.message(6) {
                val array = types.of(TypeMetadata.of(KnownClasses.array, type), null)
                functions.special(writer, values(tables, enumeration), "values", array, SyntheticBodyKind.ENUM_VALUES)
            }
        }
        writer.message(MEMBER) {
            writer.message(6) {
                val signature = tables.signatures.member(enumeration.name.packageName, enumeration.name, "valueOf", "valueOf#static(kotlin.String){}")
                val symbol = Symbols.code(SymbolKind.FUNCTION, signature)
                functions.special(writer, symbol, "valueOf", enumeration.type, SyntheticBodyKind.ENUM_VALUEOF)
            }
        }
        writer.message(MEMBER) { writer.message(7) { entries(writer, enumeration, type) } }
    }

    private fun entries(writer: MessageWriter, enumeration: ClassScope, type: TypeMetadata) {
        val property = tables.signatures.member(enumeration.name.packageName, enumeration.name, "entries", "#static{}entries")
        val getter = tables.signatures.accessor(property, "<get-entries>", "<get-entries>#static(){}")
        tables.base(writer, Symbols.code(SymbolKind.PROPERTY, property), PROPERTY_FLAGS, origin = Origin.ENUM_MEMBER)
        writer.int(2, tables.strings.of("entries"))
        writer.message(4) {
            val result = types.of(TypeMetadata.of(KnownClasses.enumEntries, type), null)
            val symbol = Symbols.code(SymbolKind.FUNCTION, getter)
            functions.special(writer, symbol, "<get-entries>", result, SyntheticBodyKind.ENUM_ENTRIES)
        }
    }

    companion object {
        private const val MEMBER = 5
        private const val PROPERTY_FLAGS = 6 or (1 shl 9)

        fun values(tables: FileTables, enumeration: ClassScope): Long = Symbols.code(
            SymbolKind.FUNCTION,
            tables.signatures.member(enumeration.name.packageName, enumeration.name, "values", "values#static(){}"),
        )

        fun value(tables: FileTables, enumeration: ClassScope): Long {
            val property = tables.signatures.member(enumeration.name.packageName, enumeration.name, "value", "{}value")
            return Symbols.code(SymbolKind.FUNCTION, tables.signatures.accessor(property, "<get-value>", "<get-value>(){}"))
        }
    }
}
