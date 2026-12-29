package gg.sona.sora.fuzz

import java.nio.file.Path
import kotlin.io.path.extension
import kotlin.io.path.readLines
import kotlin.io.path.walk

class ProgramSources(root: Path) {
    val files: List<Path> = root.walk().filter { it.extension == "kt" }.toList()

    val entry: String
        get() {
            val lines = files.map { it.readLines() }.first { file -> file.any(MAIN::containsMatchIn) }
            val name = lines.firstOrNull { it.startsWith(PACKAGE) }?.removePrefix(PACKAGE)?.trim()
            return if (name == null) "main" else "$name.main"
        }

    private companion object {
        const val PACKAGE = "package "
        val MAIN = Regex("""^(suspend )?fun main\(""")
    }
}
