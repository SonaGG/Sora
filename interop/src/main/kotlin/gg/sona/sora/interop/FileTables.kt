package gg.sona.sora.interop

import gg.sona.sora.klib.SymbolKind

internal class FileTables {
    val strings = StringTable()
    val signatures = SignatureTable(strings)
    val types = TypeTable(signatures)
    val bodies = ElementTable()
    val expressions = ExpressionEncoder(this)
    val annotations = AnnotationEncoder(this)
    val mangler = Mangler()
    private var localCount = 0

    init {
        types.annotations = annotations
    }

    fun startDeclaration() {
        localCount = 0
    }

    fun local(kind: SymbolKind): Long = Symbols.code(kind, signatures.local(localCount++))

    fun external(function: ExternalFunction): Long {
        val kind = if (function.member == "<init>") SymbolKind.CONSTRUCTOR else SymbolKind.FUNCTION
        return Symbols.code(kind, signatures.of(function))
    }

    fun nameAndType(name: String, type: Int): Long = Interleaved.of(strings.of(name), type)

    fun base(
        writer: MessageWriter,
        symbol: Long,
        flags: Int = 0,
        annotations: List<AnnotationMetadata> = emptyList(),
        origin: String = Origin.STUB,
        coordinates: Int = 0,
    ) = writer.message(1) {
        writer.long(1, symbol)
        writer.int(2, strings.of(origin))
        val allFlags = if (annotations.isEmpty()) flags and HAS_ANNOTATIONS.inv() else flags or HAS_ANNOTATIONS
        if (allFlags != 0) writer.int(4, allFlags)
        for (annotation in annotations) writer.message(5) { this.annotations.write(writer, annotation) }
        if (coordinates != 0) writer.int(6, coordinates)
    }

    private companion object {
        const val HAS_ANNOTATIONS = 1
    }
}
