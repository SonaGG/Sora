package gg.sona.sora.compiler

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile

internal class ProgramCache(private val cache: ObjectCache) {
    fun restore(key: String, output: Path): Boolean {
        val content = cache.findLarge(key) ?: return false
        if (!output.isRegularFile() || output.fileSize() != content.size.toLong() || !Files.readAllBytes(output).contentEquals(content)) {
            Files.write(output, content)
        }
        return true
    }

    fun store(key: String, output: Path) = cache.storeLarge(key, Files.readAllBytes(output))

    companion object {
        fun accepts(linkerOptions: List<String>): Boolean = linkerOptions.all { it.startsWith("-l") }
    }
}
