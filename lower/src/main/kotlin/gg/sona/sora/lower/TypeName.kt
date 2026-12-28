package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind

internal class TypeName(val text: String, private val packageLength: Int, private val visibility: Int) {
    val flags: Int get() = packageLength or visibility

    companion object {
        private const val SHOWS_PACKAGE = 0x4000
        private const val SHOWS_NAME = 0x8000

        fun of(type: Declaration, resolver: Resolver): TypeName {
            if (!type.isLocal) return TypeName(type.dottedName, type.name.substringBefore('/').length, SHOWS_PACKAGE or SHOWS_NAME)
            if (type.parent != null && !isHidden(type)) return local(type, type.simpleName, SHOWS_NAME)
            return local(type, path(type, resolver), if (isHidden(type)) 0 else SHOWS_NAME)
        }

        fun ofReference(function: Declaration, resolver: Resolver): TypeName = local(function, path(function, resolver), 0)

        private fun path(declaration: Declaration, resolver: Resolver): String {
            val enclosing = LocalContainers.of(declaration, resolver).asReversed().filter { it.kind != NodeKind.ANONYMOUS_INITIALIZER && !isHidden(it) }.map { it.simpleName }
            val name = when {
                declaration.simpleName == "<no name provided>" -> "1"
                isHidden(declaration) -> "lambda\$0"
                else -> declaration.simpleName
            }
            return (enclosing + name).joinToString("$")
        }

        private fun isHidden(declaration: Declaration): Boolean = declaration.simpleName.startsWith('<')

        private fun local(declaration: Declaration, name: String, visibility: Int): TypeName {
            val packageName = declaration.source.packageName
            return TypeName(if (packageName.isEmpty()) name else "$packageName.$name", packageName.length, visibility)
        }
    }
}
