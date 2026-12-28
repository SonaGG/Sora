package gg.sona.sora.client

import java.io.File

class ProgramRequest private constructor(private val arguments: List<String>, val sources: List<String>) {
    fun libraryArguments(library: File): Array<String> {
        val kept = ArrayList<String>()
        var index = 0
        while (index < arguments.size) {
            val argument = arguments[index]
            when (argument) {
                in OUTPUTS, in PRODUCES, in ENTRIES -> index++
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
        private val OUTPUTS = setOf("-output", "-o")
        private val PRODUCES = setOf("-produce", "-p")
        private val ENTRIES = setOf("-entry", "-e")
        private val LINKED = setOf("-linker-options", "-linker-option", "-include-binary", "-ib", "-native-library", "-nl")
        private val LINKED_PREFIXES = listOf("-Xoverride-konan-properties", "-Xpre-link-caches", "-Xexport-library=")
        private val FLAGS = setOf("-opt", "-g", "-enable-assertions", "-ea")
        private val LINKER_PREFIXES = listOf("-Xbinary=", "-Xcache", "-Xauto-cache", "-Xpartial-linkage", "-Xadd-light-debug", "-Xg0", "-Xgeneric-safe-casts")
        private val TESTS = setOf("-generate-test-runner", "-tr", "-generate-worker-test-runner", "-trw", "-generate-no-exit-test-runner", "-trn")
        private val VALUES = setOf(
            "-target", "-library", "-l", "-repo", "-r", "-module-name", "-language-version", "-api-version", "-opt-in", "-P",
            "-friend-modules", "-manifest", "-kotlin-home",
        ) + OUTPUTS + PRODUCES + ENTRIES
        private const val TARGET = "mingw_x64"

        fun of(arguments: List<String>): ProgramRequest? {
            val values = HashMap<String, String>()
            val sources = ArrayList<String>()
            var index = 0
            while (index < arguments.size) {
                val argument = arguments[index]
                when {
                    argument in TESTS || argument in LINKED || LINKED_PREFIXES.any(argument::startsWith) -> return null
                    argument in VALUES -> values[argument] = arguments.getOrNull(++index) ?: return null
                    argument.startsWith("-") -> Unit
                    argument.endsWith(".kt") || File(argument).isDirectory -> sources.add(argument)
                    else -> return null
                }
                index++
            }
            val kind = PRODUCES.mapNotNull(values::get).firstOrNull() ?: "program"
            val target = values["-target"] ?: TARGET.takeIf { File.separatorChar == '\\' }
            val hasProgram = sources.isNotEmpty() || arguments.any { it.startsWith("-Xinclude=") }
            return if (kind == "program" && target == TARGET && hasProgram) ProgramRequest(arguments, sources) else null
        }
    }
}
