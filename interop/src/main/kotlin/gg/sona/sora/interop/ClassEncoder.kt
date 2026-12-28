package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException
import gg.sona.sora.klib.SymbolKind

internal class ClassEncoder(private val tables: FileTables, private val classes: (ClassName) -> ClassMetadata?) {
    private val functions = FunctionEncoder(tables)
    private val properties = PropertyEncoder(tables, functions)
    private val enumMembers = EnumMembers(tables, functions)

    fun function(writer: MessageWriter, function: FunctionMetadata, packageName: String): Int {
        var signature = 0
        writer.message(6) { signature = functions.function(writer, function, packageName, null, UNDEFINED) }
        return signature
    }

    fun property(writer: MessageWriter, property: PropertyMetadata, packageName: String): Int {
        var signature = 0
        writer.message(7) { signature = properties.encode(writer, property, packageName, null, UNDEFINED, null) }
        return signature
    }

    fun type(writer: MessageWriter, metadata: ClassMetadata): Int {
        val scope = ClassScope(metadata, null, tables)
        encode(writer, scope, UNDEFINED)
        return scope.signature
    }

    private fun encode(writer: MessageWriter, scope: ClassScope, coordinates: Int): Unit = writer.message(2) {
        val metadata = scope.metadata
        val packageName = scope.name.packageName
        tables.base(
            writer, Symbols.code(SymbolKind.CLASS, scope.signature), metadata.flags and CLASS_MASK, metadata.annotations, coordinates = coordinates,
        )
        writer.int(2, tables.strings.of(scope.name.simpleName))
        functions.thisReceiver(writer, 3, scope)
        var enumValue: Long? = null
        for (constructor in metadata.constructors) member(writer) {
            writer.message(3) {
                val parameters = functions.constructor(writer, constructor, scope)
                if (scope.isEnum && constructor.isPrimary) enumValue = parameters.firstOrNull()
            }
        }
        for (property in metadata.properties) member(writer) {
            writer.message(7) { properties.encode(writer, property, packageName, scope, 0, enumValue.takeIf { property.name == "value" }) }
        }
        for (function in metadata.functions) member(writer) {
            writer.message(6) { functions.function(writer, function, packageName, scope, 0) }
        }
        for (entry in metadata.entries) member(writer) { writer.message(4) { entry(writer, entry, scope) } }
        for (name in metadata.nested) {
            val nested = classes(scope.name.nested(name)) ?: continue
            member(writer) { encode(writer, ClassScope(nested, scope, tables), 0) }
        }
        if (scope.isEnum) enumMembers.encode(writer, scope)
        val supertypes = metadata.supertypes.map { tables.types.of(it, null) }
        writer.message(6) { supertypes.forEach { writer.varint(it.toLong()) } }
    }

    private fun entry(writer: MessageWriter, entry: EnumEntryMetadata, scope: ClassScope) {
        val symbol = Symbols.code(SymbolKind.ENUM_ENTRY, tables.signatures.entry(scope.name, entry.name))
        tables.base(writer, symbol, annotations = entry.annotations)
        writer.int(2, tables.strings.of(entry.name))
        if (!scope.isEnum) return
        val value = entry.annotations.firstOrNull { KnownClasses.isConstantValue(it.type) }?.argument("value")
            ?: throw MalformedKlibException("Enum entry ${scope.name}.${entry.name} has no constant value")
        val constructor = scope.metadata.constructors.firstOrNull { it.isPrimary }
            ?: throw MalformedKlibException("Enum ${scope.name} has no primary constructor")
        val target = Symbols.code(SymbolKind.CONSTRUCTOR, functions.signature(constructor, scope))
        writer.int(3, tables.expressions.enumEntry(target, value))
    }

    private inline fun member(writer: MessageWriter, write: () -> Unit) = writer.message(5, write)

    private companion object {
        const val UNDEFINED = 1
        const val CLASS_MASK = 0xFFFF
    }
}
