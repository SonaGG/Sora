package gg.sona.sora.server

import gg.sona.sora.codegen.OptimizationLevel
import gg.sona.sora.codegen.Target
import java.nio.file.Path

class ProgramOptions(
    val klibs: List<Path>,
    val entry: String,
    val output: Path,
    val target: Target,
    val level: OptimizationLevel,
    val tested: Set<Path>,
    val linkerOptions: List<String>,
    val usesPlatform: Boolean,
    val checksAssertions: Boolean,
    val debuggable: Boolean,
    val tuning: TuningOptions,
    val exporting: Set<Path>,
    val binaries: List<Path>,
) {
    companion object {
        private const val INCLUDE = "-Xinclude="
        private const val TARGET = "-target"
        private val LIBRARIES = setOf("-library", "-l")
        private val OUTPUTS = setOf("-output", "-o")
        private val PRODUCES = setOf("-produce", "-p")
        private val ENTRIES = setOf("-entry", "-e")
        private val WITHOUT_PLATFORM = setOf("-no-default-libs", "-nodefaultlibs")
        private val ASSERTIONS = setOf("-enable-assertions", "-ea")
        private val BINARIES = setOf("-include-binary", "-ib", "-native-library", "-nl")
        private const val LINKER_OPTION = "-linker-option"
        private const val LINKER_OPTIONS = "-linker-options"
        private val OTHER_VALUES = setOf(
            TARGET, "-repo", "-r", "-module-name", "-language-version", "-api-version", "-opt-in", "-P",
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
        private val VALUES = LIBRARIES + OUTPUTS + PRODUCES + ENTRIES + BINARIES + OTHER_VALUES + LINKER_OPTION + LINKER_OPTIONS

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
            val name = values.lastOrNull { it.first == TARGET }?.second ?: Target.host.klibName
            val target = Target.ofKlib(name)
            val entry = values.lastOrNull { it.first in ENTRIES }?.second ?: runner ?: "main"
            val tuning = TuningOptions(flags, target)
            val isShared = values.lastOrNull { it.first in PRODUCES }?.second == "dynamic"
            val extension = if (isShared) target.sharedExtension else target.extension
            return ProgramOptions(
                klibs = included + libraries,
                entry = "${entry.substringBeforeLast('.', "")}/${entry.substringAfterLast('.')}",
                output = directory.resolve(if (output.endsWith(extension)) output else output + extension),
                target = target,
                level = when {
                    "-opt" !in flags -> OptimizationLevel.DEBUG
                    tuning.isSmall -> OptimizationLevel.SIZE
                    else -> OptimizationLevel.RELEASE
                },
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
                tuning = tuning,
                exporting = if (isShared) included.toSet() else emptySet(),
                binaries = values.filter { it.first in BINARIES }.map { directory.resolve(it.second) },
            )
        }
    }
}
