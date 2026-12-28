package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException
import gg.sona.sora.klib.SymbolKind

internal class ConstructorBodyEncoder(private val tables: FileTables) {
    private val expressions = tables.expressions
    private val types = tables.types

    fun encode(constructor: ConstructorMetadata, parameters: LongArray, owner: ClassScope): Int? {
        if (!constructor.isPrimary) return if (owner.isStruct) expressions.blockBody {} else null
        val outer = owner.outer
        return when {
            owner.isStruct -> delegateParameter(ExternalFunction.STRUCT_CONSTRUCTOR, constructor, parameters, owner)
            owner.isEnum -> enumClass(owner)
            owner.isEnumVariable -> delegateParameter(ExternalFunction.ENUM_VARIABLE_CONSTRUCTOR, constructor, parameters, owner)
            owner.isEnumCompanion -> delegate(ExternalFunction.ANY_CONSTRUCTOR, owner) {}
            owner.isCompanion && outer?.isStruct == true -> {
                val layout = owner.requireAnnotation(KnownClasses.structLayout)
                delegate(ExternalFunction.STRUCT_TYPE_CONSTRUCTOR, owner) { writer ->
                    argument(writer, layout, "size")
                    argument(writer, layout, "align")
                }
            }
            owner.isCompanion && outer?.isEnumVariable == true -> {
                val size = owner.requireAnnotation(KnownClasses.enumSize)
                delegate(ExternalFunction.PRIMITIVE_TYPE_CONSTRUCTOR, owner) { argument(it, size, "size") }
            }
            else -> null
        }
    }

    private fun delegateParameter(target: ExternalFunction, constructor: ConstructorMetadata, parameters: LongArray, owner: ClassScope): Int {
        if (parameters.isEmpty()) throw MalformedKlibException("Constructor of ${owner.name} has no parameter")
        val type = types.of(constructor.parameters[0].type, null)
        return delegate(target, owner) { expressions.get(it, 3, type, parameters[0]) }
    }

    private inline fun delegate(target: ExternalFunction, owner: ClassScope, arguments: (MessageWriter) -> Unit): Int =
        body(26, target, owner, arguments)

    private fun enumClass(owner: ClassScope): Int = body(27, ExternalFunction.ENUM_CONSTRUCTOR, owner) { writer ->
        repeat(2) { expressions.missing(writer, 3) }
        writer.message(4) { writer.varint(owner.type.toLong()) }
    }

    private inline fun body(case: Int, target: ExternalFunction, owner: ClassScope, arguments: (MessageWriter) -> Unit): Int {
        val unit = types.of(KnownClasses.unit)
        return expressions.blockBody { writer ->
            expressions.statement(writer) {
                writer.message(3) {
                    expressions.header(writer, unit)
                    writer.message(case) {
                        writer.long(1, tables.external(target))
                        arguments(writer)
                    }
                }
            }
            expressions.statement(writer) {
                writer.message(3) {
                    expressions.header(writer, unit)
                    writer.message(28) { writer.long(1, Symbols.code(SymbolKind.CLASS, owner.signature)) }
                }
            }
        }
    }

    private fun argument(writer: MessageWriter, annotation: AnnotationMetadata, name: String) {
        val value = annotation.argument(name) ?: throw MalformedKlibException("Annotation ${annotation.type} has no $name")
        tables.annotations.value(writer, 3, value)
    }
}
