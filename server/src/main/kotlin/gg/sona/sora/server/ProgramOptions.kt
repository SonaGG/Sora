package gg.sona.sora.server

import gg.sona.sora.codegen.OptimizationLevel
import java.nio.file.Path

class ProgramOptions(
    val klibs: List<Path>,
    val entry: String,
    val output: Path,
    val level: OptimizationLevel,
    val ignored: List<String>,
) {
    companion object {
        private const val INCLUDE = "-Xinclude="
        private const val BINARY = "-Xbinary="
        private const val EXTENSION = ".exe"
        private val LIBRARIES = setOf("-library", "-l")
        private val OUTPUTS = setOf("-output", "-o")
        private val ENTRIES = setOf("-entry", "-e")
        private val OTHER_VALUES = setOf(
            "-target", "-produce", "-p", "-repo", "-r", "-module-name", "-language-version", "-api-version", "-opt-in", "-P",
            "-friend-modules", "-manifest", "-kotlin-home",
        )
        private val VALUES = LIBRARIES + OUTPUTS + ENTRIES + OTHER_VALUES

        fun parse(directory: Path, arguments: List<String>): ProgramOptions {
            val values = ArrayList<Pair<String, String>>()
            val flags = ArrayList<String>()
            var index = 0
            while (index < arguments.size) {
                val argument = arguments[index++]
                if (argument in VALUES) values.add(argument to arguments[index++]) else flags.add(argument)
            }
            val included = flags.filter { it.startsWith(INCLUDE) }.map { it.removePrefix(INCLUDE) }
            val libraries = values.filter { it.first in LIBRARIES }.map { it.second }
            val output = values.lastOrNull { it.first in OUTPUTS }?.second ?: "program"
            val entry = values.lastOrNull { it.first in ENTRIES }?.second ?: "main"
            return ProgramOptions(
                klibs = (included + libraries).map(directory::resolve),
                entry = "${entry.substringBeforeLast('.', "")}/${entry.substringAfterLast('.')}",
                output = directory.resolve(if (output.endsWith(EXTENSION)) output else output + EXTENSION),
                level = if ("-opt" in flags) OptimizationLevel.RELEASE else OptimizationLevel.DEBUG,
                ignored = flags.filter { it.startsWith(BINARY) },
            )
        }
    }
}
