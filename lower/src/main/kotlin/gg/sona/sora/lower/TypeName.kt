package gg.sona.sora.lower

internal class TypeName(val text: String, val packageLength: Int) {
    companion object {
        const val NO_PACKAGE = 0xFFFF

        fun of(type: Declaration): TypeName {
            if (type.isLocal) return TypeName(type.simpleName.takeUnless { it.startsWith('<') }.orEmpty(), NO_PACKAGE)
            val packageName = type.name.substringBefore('/')
            return TypeName(type.dottedName, packageName.length)
        }
    }
}
