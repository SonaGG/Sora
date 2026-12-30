package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind

internal class NameTable(private val program: ProgramLowering) {
    private val inventors = HashMap<SourceFile, NameInventor>()

    fun of(declaration: Declaration): String? = of(declaration.scope)?.names?.get(declaration.symbol.code)

    fun ofType(type: Declaration): TypeName {
        val owners = generateSequence(type) { it.owner }
        if (!type.isLocal && owners.none { it.parent?.kind == NodeKind.ENUM_ENTRY }) return TypeName.of(type)
        if (type.isLocal) return nameLocal(type)
        return TypeName.of(type, owners.toList().asReversed().joinToString(".") { of(it) ?: it.simpleName })
    }

    private fun nameLocal(type: Declaration): TypeName {
        val isShown = !type.simpleName.startsWith('<')
        return TypeName.local(type, of(type) ?: if (isShown) type.simpleName else UNNAMED, isShown)
    }

    fun ofReference(function: Declaration): TypeName = TypeName.local(function, of(function) ?: UNNAMED, isShown = false)

    fun containerOfConversion(scope: Scope, type: Declaration): String = inventor(scope.root.source).containerOfConversion(type)

    fun ofConversion(source: SourceFile, container: String, type: Declaration): TypeName {
        val name = "sam$${type.dottedName.replace('.', '_')}$0"
        return TypeName.of(source, if (container.isEmpty()) name else "$container.$name")
    }

    private fun of(scope: Scope): LocalNames? {
        val caller = scope.caller ?: return inventor(scope.source).names
        return of(caller)?.sites?.get(scope.site)
    }

    private fun inventor(source: SourceFile): NameInventor = inventors.getOrPut(source) {
        val inventor = NameInventor(program, source).also(NameInventor::run)
        val references = inventor.delegateReferences
        if (references == 0) inventor else NameInventor(program, source, references).also(NameInventor::run)
    }

    private companion object {
        const val UNNAMED = "1"
    }
}
