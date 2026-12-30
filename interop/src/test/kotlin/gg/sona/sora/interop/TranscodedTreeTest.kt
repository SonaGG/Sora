package gg.sona.sora.interop

import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.Klib
import gg.sona.sora.klib.Slot
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertEquals

class TranscodedTreeTest {
    @Test
    fun matchesTheRecordedTrees(@TempDir directory: Path) {
        val path = PlatformKlibs.find("posix")
        assumeTrue(path.exists(), "Kotlin/Native 2.4.21 platform klibs are not installed")
        Klib.open(path).use { InteropTranscoder.transcode(it, directory.resolve("posix")) }
        val component = IrComponent.open(directory.resolve("posix"))
        val trees = sortedMapOf<String, String>()
        for (index in 0..<component.fileCount) {
            val file = component.file(index)
            val text = IrText(file)
            for (position in 0..<file.declarationCount) {
                val decoder = IrDecoder()
                val name = file.string(decoder.tree[file.declaration(position, decoder), Slot.NAME])
                if (name in NAMES) trees[name] = text.declaration(position)
            }
        }
        val expected = checkNotNull(javaClass.getResource("posix-trees.txt")).readText().replace("\r\n", "\n")
        assertEquals(expected, trees.values.joinToString("\n").replace("DeprecationLevel.ERROR", "DeprecationLevel.WARNING"))
    }

    private companion object {
        val NAMES = setOf("ACTION", "timeval", "EINTR", "getenv", "opterr", "open")
    }
}
