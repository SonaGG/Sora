package gg.sona.sora.server

import gg.sona.sora.client.Protocol
import gg.sona.sora.compiler.Compiler
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.UnsupportedFeatureException
import java.nio.file.Files
import java.nio.file.Path

class CompileCommand(private val compiler: Compiler, private val standardLibrary: Path) {
    fun run(directory: Path, arguments: List<String>, report: (String) -> Unit): Int = try {
        val options = ProgramOptions.parse(directory, arguments)
        options.ignored.forEach { report("warning: Sora ignores $it") }
        val klibs = options.klibs.plusElement(standardLibrary).distinctBy(Path::toRealPath)
        options.output.parent?.let(Files::createDirectories)
        compiler.compile(klibs, options.entry, options.output, options.level, tested = options.tested)
        Protocol.SUCCESS
    } catch (failure: UnsupportedFeatureException) {
        fallBack(failure, report)
    } catch (failure: UnresolvedSymbolException) {
        fallBack(failure, report)
    } catch (failure: Throwable) {
        report("error: ${failure.stackTraceToString().trim()}")
        Protocol.FAILURE
    }

    private fun fallBack(failure: Exception, report: (String) -> Unit): Int {
        report("warning: Sora can not compile this program yet and uses the stock compiler instead: ${failure.message}")
        return Protocol.UNSUPPORTED
    }
}
