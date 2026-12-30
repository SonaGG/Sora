package gg.sona.sora.conformance

import gg.sona.sora.codegen.Target
import java.nio.file.Path
import kotlin.io.path.createDirectories
import kotlin.io.path.exists
import kotlin.io.path.writeText
import kotlin.system.exitProcess
import kotlin.time.measureTimedValue

object Main {
    @JvmStatic
    fun main(arguments: Array<String>) {
        val processors = maxOf(1, Runtime.getRuntime().availableProcessors() / 2)
        val options = try {
            Options.parse(arguments.toList(), processors)
        } catch (failure: IllegalArgumentException) {
            System.err.println("${failure.message}\n${Options.USAGE}")
            exitProcess(2)
        }
        if (Target.host.isWindows) ProcessorLimit.apply(processors)
        val home = directory("sora.conformance.home")
        val kotlinHome = directory("sora.kotlin.home")
        val version = kotlinHome.fileName.toString().substringAfterLast('-')
        val checkout = home.resolve("out/box-tests-$version")
        if (options.fetches) BoxTestsFetcher(checkout, "v$version").fetch()
        val tests = checkout.resolve(BoxTestsFetcher.TESTS)
        check(tests.exists()) { "No test data in $tests, download it with --fetch" }
        val (report, duration) = measureTimedValue { measure(home, kotlinHome, tests, options) }
        write(home.resolve("build/report"), report)
        println("Finished in $duration")
        if (report.passRate < options.minimum) {
            System.err.println("Fewer than ${options.minimum}% of the tests passed")
            exitProcess(1)
        }
        exitProcess(0)
    }

    private fun measure(home: Path, kotlinHome: Path, tests: Path, options: Options): Report {
        val mode = if (options.level == "DEBUG") "DEBUG" else "OPT"
        val selection = Selection.load(tests, Applicability(NativeConditions(mode), options.includesReflect))
        return Harness(home, kotlinHome, options, selection).run()
    }

    private fun write(directory: Path, report: Report) {
        directory.createDirectories()
        val text = TextReport(report).render()
        directory.resolve("report.txt").writeText(text)
        directory.resolve("report.json").writeText(JsonReport(report).render())
        println(text)
        println("Written to $directory")
    }

    private fun directory(property: String): Path =
        Path.of(requireNotNull(System.getProperty(property)) { "System property $property is not set" })
}
