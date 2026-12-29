package gg.sona.sora.client

import java.io.File

class ProgramRequest private constructor(private val arguments: List<String>, val sources: List<String>) {
    fun libraryArguments(library: File): Array<String> {
        val kept = ArrayList<String>()
        var index = 0
        while (index < arguments.size) {
            val argument = arguments[index]
            when (argument) {
                in OUTPUTS, in PRODUCES, in ENTRIES, in LINKER_OPTIONS -> index++
                in FLAGS -> Unit
                in VALUES -> {
                    kept.add(argument)
                    kept.add(arguments[++index])
                }
                else -> if (LINKER_PREFIXES.none(argument::startsWith)) kept.add(argument)
            }
            index++
        }
        return (kept + listOf("-produce", "library", "-output", library.path)).toTypedArray()
    }

    fun programArguments(library: File): List<String> = arguments.filterNot(sources::contains) + "-Xinclude=${library.path}"

    companion object {
        private const val OVERRIDES = "-Xoverride-konan-properties="
        private val TUNING = listOf("llvmInlineThreshold", "targetCpu", "targetCpuFeatures")
        private val OUTPUTS = setOf("-output", "-o")
        private val PRODUCES = setOf("-produce", "-p")
        private val ENTRIES = setOf("-entry", "-e")
        private val LINKER_OPTIONS = setOf("-linker-options", "-linker-option")
        private val LINKED = setOf("-include-binary", "-ib", "-native-library", "-nl")
        private val LINKED_PREFIXES = listOf("-Xpre-link-caches", "-Xexport-library=", "-Xbinary=sanitizer=")
        private val FLAGS = setOf("-opt", "-g", "-enable-assertions", "-ea")
        private val LINKER_PREFIXES = listOf(OVERRIDES, "-Xbinary=", "-Xcache", "-Xauto-cache", "-Xpartial-linkage", "-Xadd-light-debug", "-Xg0", "-Xgeneric-safe-casts")
        private val VALUES = setOf(
            "-target", "-library", "-l", "-repo", "-r", "-module-name", "-language-version", "-api-version", "-opt-in", "-P",
            "-friend-modules", "-manifest", "-kotlin-home",
        ) + OUTPUTS + PRODUCES + ENTRIES + LINKER_OPTIONS
        private val SHARED = setOf("dynamic", "static")
        private val HOST = HostTarget.name
        private val PROGRAM_TARGETS = setOf("mingw_x64", "linux_x64", "linux_arm64", "macos_arm64", "macos_x64")
        private val LIBRARY_TARGETS = setOf("mingw_x64", "linux_x64", "linux_arm64")

        fun obstacle(arguments: List<String>): String? {
            val kind = arguments.zipWithNext().lastOrNull { it.first in PRODUCES }?.second ?: "program"
            val target = arguments.zipWithNext().lastOrNull { it.first == "-target" }?.second ?: HOST
            return when {
                isSupported(kind, target) -> arguments.firstOrNull(::needsStockLinking)
                kind in SHARED -> "-produce $kind"
                else -> null
            }
        }

        fun of(arguments: List<String>): ProgramRequest? {
            val values = HashMap<String, String>()
            val sources = ArrayList<String>()
            var index = 0
            while (index < arguments.size) {
                val argument = arguments[index]
                when {
                    needsStockLinking(argument) -> return null
                    argument in VALUES -> values[argument] = arguments.getOrNull(++index) ?: return null
                    argument.startsWith("-") -> Unit
                    argument.endsWith(".kt") || File(argument).isDirectory -> sources.add(argument)
                    else -> return null
                }
                index++
            }
            val kind = PRODUCES.mapNotNull(values::get).firstOrNull() ?: "program"
            val target = values["-target"] ?: HOST
            val hasProgram = sources.isNotEmpty() || arguments.any { it.startsWith("-Xinclude=") }
            return if (isSupported(kind, target) && hasProgram) ProgramRequest(arguments, sources) else null
        }

        private fun isSupported(kind: String, target: String): Boolean = when (kind) {
            "program" -> target in PROGRAM_TARGETS
            "dynamic" -> target in LIBRARY_TARGETS
            else -> false
        }

        private fun needsStockLinking(argument: String): Boolean =
            argument in LINKED || LINKED_PREFIXES.any(argument::startsWith) || argument.startsWith(OVERRIDES) && !isTuning(argument)

        private fun isTuning(argument: String): Boolean = argument.removePrefix(OVERRIDES).split(';').filter(String::isNotEmpty).all { override ->
            override.substringBefore('=').substringBefore('.') in TUNING
        }
    }
}
