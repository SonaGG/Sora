package gg.sona.sora.compiler

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteIfExists
import kotlin.io.path.fileSize
import kotlin.io.path.isRegularFile

internal class ProgramCache(private val cache: ObjectCache) {
    fun restore(key: String, outputs: List<Path>): Boolean {
        val contents = outputs.indices.map { cache.findLarge(keyOf(key, it)) ?: return false }
        outputs.forEachIndexed { index, output -> update(output, contents[index]) }
        outputs.first().toFile().setExecutable(true, false)
        return true
    }

    fun store(key: String, outputs: List<Path>) = outputs.forEachIndexed { index, output -> cache.storeLarge(keyOf(key, index), Files.readAllBytes(output)) }

    private fun keyOf(key: String, index: Int): String = if (index == 0) key else "$key-$index"

    private fun update(output: Path, content: ByteArray) {
        if (!output.isRegularFile() || output.fileSize() != content.size.toLong() || !Files.readAllBytes(output).contentEquals(content)) {
            output.deleteIfExists()
            Files.write(output, content)
        }
    }

    companion object {
        fun accepts(linkerOptions: List<String>): Boolean = linkerOptions.all { it.startsWith("-l") }
    }
}
