package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException

internal class ClassScope(val metadata: ClassMetadata, val outer: ClassScope?, tables: FileTables) {
    val name: ClassName = metadata.name
    val signature: Int = tables.signatures.of(name)
    val type: Int = tables.types.of(name)
    val isStruct: Boolean = metadata.extends(KnownClasses.struct)
    val isEnum: Boolean = metadata.extends(KnownClasses.enum)
    val isCompanion: Boolean = metadata.flags ushr KIND_OFFSET and KIND_MASK == COMPANION

    val isEnumVariable: Boolean = outer?.isEnum == true && name.simpleName == "Var"

    val isEnumCompanion: Boolean = outer?.isEnum == true && isCompanion

    fun requireAnnotation(type: ClassName): AnnotationMetadata =
        metadata.annotation(type) ?: throw MalformedKlibException("$name has no annotation $type")

    private companion object {
        const val KIND_OFFSET = 6
        const val KIND_MASK = 7
        const val COMPANION = 6
    }
}
