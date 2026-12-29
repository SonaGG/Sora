package gg.sona.sora.lower

internal class LibraryExports(private val program: ProgramLowering, private val libraries: List<Library>) {
    fun declare(): List<ExportedFunction> {
        val exports = libraries.flatMap { library -> library.entries.exports.map(library::declaration) }.mapNotNull(::export)
        if (exports.isEmpty()) throw UnsupportedFeatureException("A library without functions that have a @CName")
        exports.groupBy { it.name }.values.firstOrNull { it.size > 1 }?.let { throw UnsupportedFeatureException("Several functions with the @CName ${it.first().name}") }
        return exports
    }

    private fun export(function: Declaration): ExportedFunction? {
        val name = Annotations.argument(function, ANNOTATION)?.ifEmpty { null } ?: return null
        if (function.isSuspend) throw UnsupportedFeatureException("Suspending function $name with a @CName")
        val types = program.foreignTypes.of(function)
        program.callbacks.export(function, "$PREFIX$name")
        return ExportedFunction(name, HeaderTypes.result(types.result), types.parameters.map(HeaderTypes::of))
    }

    companion object {
        private const val PREFIX = "export:"
        const val ANNOTATION = "kotlin.native/CName"
    }
}
