package gg.sona.sora.client

import java.io.File

class Tool(private val installation: Installation, private val stock: StockCompiler) {
    fun run(arguments: Array<String>) {
        val isCompiler = arguments.firstOrNull() == COMPILER
        val expanded = if (isCompiler) ArgumentFiles.expand(arguments.drop(1)) else emptyList()
        val request = if (isCompiler && !isDisabled()) ProgramRequest.of(expanded) else null
        if (request == null) {
            if (isCompiler && !isDisabled()) ProgramRequest.obstacle(expanded)?.let { reportStock(it, expanded) }
            return stock.run(arguments)
        }
        if (request.sources.isEmpty()) return compile(expanded, arguments)
        val library = File.createTempFile("sora", ".klib")
        try {
            stock.run(arrayOf(COMPILER) + request.libraryArguments(library))
            compile(request.programArguments(library), arguments)
        } finally {
            library.delete()
        }
    }

    private fun compile(program: List<String>, original: Array<String>) {
        when (val code = CompilerServer(installation).compile(program)) {
            Protocol.SUCCESS -> return
            Protocol.UNSUPPORTED -> stock.run(original)
            else -> throw ProgramCompilationException("Sora could not compile the program (exit code $code)")
        }
    }

    private fun reportStock(argument: String, arguments: List<String>) {
        if (StockFallback.isRefused(arguments)) throw ProgramCompilationException(StockFallback.refusal("it does not support $argument yet"))
        System.err.println("warning: Sora does not support $argument yet and uses the stock compiler instead")
    }

    private fun isDisabled(): Boolean = System.getProperty("sora.enabled") == "false" || System.getenv("SORA_ENABLED") == "false"

    companion object {
        private const val COMPILER = "konanc"

        fun fromInstallation(entryPoint: String): Tool {
            val installation = Installation.locate()
            return Tool(installation, StockCompiler(installation.stockJar, entryPoint))
        }
    }
}
