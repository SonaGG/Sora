package gg.sona.sora.interop

import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.SymbolKind

internal class TypeTable(private val signatures: SignatureTable) {
    private val table = InternTable()
    private val plain = HashMap<ClassName, Int>()
    lateinit var annotations: AnnotationEncoder

    val elements: ElementTable get() = table.elements

    fun of(type: ClassName): Int = plain.getOrPut(type) { create(TypeMetadata.of(type), null) }

    fun of(type: TypeMetadata, parameters: TypeParameters?): Int {
        val isPlain = type.type != null && !type.isNullable && type.arguments.isEmpty() && type.annotations.isEmpty()
        return if (isPlain) of(type.type) else create(type, parameters)
    }

    private fun create(type: TypeMetadata, parameters: TypeParameters?): Int {
        val symbol = if (type.type != null) Symbols.code(SymbolKind.CLASS, signatures.of(type.type)) else TypeParameters.symbol(parameters, type.parameter)
        val arguments = LongArray(type.arguments.size) { index ->
            val argument = type.arguments[index]
            if (argument.type == null || argument.projection == Projection.STAR) 0L
            else (of(argument.type, parameters).toLong() shl 2) or argument.projection.code.toLong()
        }
        val annotations = type.annotations.map { annotation -> MessageWriter().also { annotations.write(it, annotation) } }
        val nullability = if (type.isNullable) Nullability.MARKED_NULLABLE else Nullability.DEFINITELY_NOT_NULL
        val writer = table.writer
        writer.message(5) {
            for (annotation in annotations) writer.message(1, annotation)
            writer.long(2, symbol)
            writer.int(3, nullability.ordinal)
            if (arguments.isNotEmpty()) writer.message(4) { arguments.forEach(writer::varint) }
        }
        return table.commit()
    }
}
