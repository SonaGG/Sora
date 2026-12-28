package gg.sona.sora.server

import gg.sona.sora.codegen.OptimizationLevel
import java.nio.file.Path

class ProgramOptions(
    val klibs: List<Path>,
    val entry: String,
    val output: Path,
    val level: OptimizationLevel,
    val tested: Set<Path>,
    val linkerOptions: List<String>,
    val usesPlatform: Boolean,
    val checksAssertions: Boolean,
    val debuggable: Boolean,
    val ignored: List<String>,
) {
    companion object {
        private const val INCLUDE = "-Xinclude="
        private const val BINARY = "-Xbinary="
        private const val EXTENSION = ".exe"
        private val LIBRARIES = setOf("-library", "-l")
        private val OUTPUTS = setOf("-output", "-o")
        private val ENTRIES = setOf("-entry", "-e")
        private val WITHOUT_PLATFORM = setOf("-no-default-libs", "-nodefaultlibs")
        private val ASSERTIONS = setOf("-enable-assertions", "-ea")
        private const val LINKER_OPTION = "-linker-option"
        private const val LINKER_OPTIONS = "-linker-options"
        private val OTHER_VALUES = setOf(
            "-target", "-produce", "-p", "-repo", "-r", "-module-name", "-language-version", "-api-version", "-opt-in", "-P",
            "-friend-modules", "-manifest", "-kotlin-home",
        )
        private const val TESTS = "kotlin.native.internal.test"
        private val TEST_RUNNERS = mapOf(
            "-generate-test-runner" to "$TESTS.main",
            "-tr" to "$TESTS.main",
            "-generate-worker-test-runner" to "$TESTS.worker",
            "-trw" to "$TESTS.worker",
            "-generate-no-exit-test-runner" to "$TESTS.mainNoExit",
            "-trn" to "$TESTS.mainNoExit",
        )
        private val VALUES = LIBRARIES + OUTPUTS + ENTRIES + OTHER_VALUES + LINKER_OPTION + LINKER_OPTIONS

        fun parse(directory: Path, arguments: List<String>): ProgramOptions {
            val values = ArrayList<Pair<String, String>>()
            val flags = ArrayList<String>()
            var index = 0
            while (index < arguments.size) {
                val argument = arguments[index++]
                if (argument in VALUES) values.add(argument to arguments[index++]) else flags.add(argument)
            }
            val included = flags.filter { it.startsWith(INCLUDE) }.map { directory.resolve(it.removePrefix(INCLUDE)) }
            val runner = flags.firstNotNullOfOrNull(TEST_RUNNERS::get)
            val libraries = values.filter { it.first in LIBRARIES }.map { directory.resolve(it.second) }
            val output = values.lastOrNull { it.first in OUTPUTS }?.second ?: "program"
            val entry = values.lastOrNull { it.first in ENTRIES }?.second ?: runner ?: "main"
            return ProgramOptions(
                klibs = included + libraries,
                entry = "${entry.substringBeforeLast('.', "")}/${entry.substringAfterLast('.')}",
                output = directory.resolve(if (output.endsWith(EXTENSION)) output else output + EXTENSION),
                level = if ("-opt" in flags) OptimizationLevel.RELEASE else OptimizationLevel.DEBUG,
                tested = if (runner != null) included.toSet() else emptySet(),
                linkerOptions = values.flatMap { (name, value) ->
                    when (name) {
                        LINKER_OPTION -> listOf(value)
                        LINKER_OPTIONS -> value.split(' ').filter(String::isNotEmpty)
                        else -> emptyList()
                    }
                },
                usesPlatform = flags.none(WITHOUT_PLATFORM::contains),
                checksAssertions = flags.any(ASSERTIONS::contains),
                debuggable = "-g" in flags,
                ignored = flags.filter { it.startsWith(BINARY) },
            )
        }
    }
}
