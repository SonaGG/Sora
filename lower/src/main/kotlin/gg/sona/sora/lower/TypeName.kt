package gg.sona.sora.lower

internal class TypeName(val text: String, private val packageLength: Int, private val visibility: Int) {
    val flags: Int get() = packageLength or visibility

    companion object {
        private const val SHOWS_PACKAGE = 0x4000
        private const val SHOWS_NAME = 0x8000

        fun of(type: Declaration): TypeName = TypeName(type.dottedName, type.name.substringBefore('/').length, SHOWS_PACKAGE or SHOWS_NAME)

        fun of(type: Declaration, name: String): TypeName = of(type.source, name)

        fun of(source: SourceFile, name: String): TypeName = create(source, name, SHOWS_PACKAGE or SHOWS_NAME)

        fun local(declaration: Declaration, name: String, isShown: Boolean): TypeName = create(declaration.scope.root.source, name, if (isShown) SHOWS_NAME else 0)

        private fun create(source: SourceFile, name: String, visibility: Int): TypeName {
            val packageName = source.packageName
            return TypeName(if (packageName.isEmpty()) name else "$packageName.$name", packageName.length, visibility)
        }
    }
}
