package gg.sona.sora.compiler

import gg.sona.sora.klib.IrComponent
import gg.sona.sora.klib.Klib
import gg.sona.sora.klib.KlibIndex
import gg.sona.sora.lower.Library
import gg.sona.sora.lower.LibraryEntries
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.invariantSeparatorsPathString
import kotlin.io.path.isRegularFile

internal class OpenKlib(private val klib: Klib, private val component: IrComponent?) {
    private val index by lazy { component?.let(KlibIndex::build) }
    private val entries by lazy { LibraryEntries.of(component, Workers) }

    val digest: String by lazy {
        val key = ContentKey("klib")
        for ((name, file) in files(klib.path)) if (klib.ir == null || !isMetadata(name)) key.add(name).add(file)
        key.finish()
    }

    fun library(): Library = Library(klib, component, { entries }) { index }

    private fun isMetadata(name: String): Boolean = name.removePrefix("default/").startsWith("linkdata/")

    private fun files(root: Path): List<Pair<String, Path>> {
        if (root.isRegularFile()) return listOf("" to root)
        return Files.walk(root).use { paths ->
            paths.filter { it.isRegularFile() }.map { root.relativize(it).invariantSeparatorsPathString to it }.toList().sortedBy { it.first }
        }
    }
}
