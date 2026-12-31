package gg.sona.sora.server

import gg.sona.sora.client.Protocol
import gg.sona.sora.client.StockFallback
import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import gg.sona.sora.compiler.Compiler
import gg.sona.sora.lower.RejectedProgramException
import gg.sona.sora.lower.UnresolvedSymbolException
import gg.sona.sora.lower.UnsupportedFeatureException
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.ConcurrentHashMap
import kotlin.io.path.listDirectoryEntries

class CompileCommand(private val compiler: Compiler, private val standardLibrary: Path) {
    private val platformLibraries = ConcurrentHashMap<Target, List<Path>>()

    fun run(directory: Path, arguments: List<String>, report: (String) -> Unit): Int = try {
        val options = ProgramOptions.parse(directory, arguments)
        val tuning = options.tuning
        tuning.warnings.forEach { report("warning: $it") }
        val platform = if (options.usesPlatform) platformLibraries(options.target) else emptyList()
        val klibs = (options.klibs + platform).plusElement(standardLibrary).distinctBy(Path::toRealPath)
        options.output.parent?.let(Files::createDirectories)
        compiler.compile(
            klibs,
            options.entry,
            options.output,
            options.target,
            options.level,
            tuning.collectsAlways,
            tested = options.tested,
            linkerOptions = options.linkerOptions + tuning.libraries,
            checksAssertions = options.checksAssertions,
            debuggable = options.debuggable,
            checksCasts = tuning.checksCasts ?: (options.level == OptimizationLevel.DEBUG),
            cpu = tuning.cpu,
            features = tuning.features,
            exporting = options.exporting,
            collects = tuning.collects,
            binaries = options.binaries,
        ).warnings.forEach { report("warning: $it") }
        Protocol.SUCCESS
    } catch (failure: UnsupportedFeatureException) {
        fallBack(failure, arguments, report)
    } catch (failure: UnresolvedSymbolException) {
        fallBack(failure, arguments, report)
    } catch (failure: RejectedProgramException) {
        report("error: ${failure.message}")
        Protocol.FAILURE
    } catch (failure: Throwable) {
        report("error: ${failure.stackTraceToString().trim()}")
        Protocol.FAILURE
    }

    private fun fallBack(failure: Exception, arguments: List<String>, report: (String) -> Unit): Int {
        if (StockFallback.isRefused(arguments)) {
            report("error: ${StockFallback.refusal(failure.message.orEmpty())}")
            return Protocol.FAILURE
        }
        report("warning: Sora can not compile this program yet and uses the stock compiler instead: ${failure.message}")
        return Protocol.UNSUPPORTED
    }

    private fun platformLibraries(target: Target): List<Path> = platformLibraries.computeIfAbsent(target) {
        standardLibrary.resolveSibling("../platform/${it.klibName}").normalize().takeIf(Files::isDirectory)?.listDirectoryEntries().orEmpty()
    }
}
