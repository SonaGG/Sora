package gg.sona.sora.conformance

import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.readLines
import kotlin.io.path.writeLines

class OlderFormat(val version: String, private val standardLibrary: Path, private val directory: Path) {
    val arguments: List<String> by lazy {
        listOf("-nostdlib", "-l", relabelled().toString(), "-XXLanguage:+ExportKlibToOlderAbiVersion", "-language-version", version, "-api-version", version)
    }

    private fun relabelled(): Path {
        val copy = directory.resolve("stdlib-$version")
        val manifest = copy.resolve("default/manifest")
        if (manifest.exists() && LABEL + version + PATCH in manifest.readLines()) return copy
        standardLibrary.toFile().copyRecursively(copy.toFile(), overwrite = true)
        manifest.writeLines(manifest.readLines().map { if (it.startsWith(LABEL)) LABEL + version + PATCH else it })
        return copy
    }

    private companion object {
        const val LABEL = "abi_version="
        const val PATCH = ".0"
    }
}
