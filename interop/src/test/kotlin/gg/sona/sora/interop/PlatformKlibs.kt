package gg.sona.sora.interop

import java.nio.file.Path
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries

internal object PlatformKlibs {
    private val distribution = Path.of(System.getProperty("user.home"), ".konan/kotlin-native-prebuilt-windows-x86_64-2.4.21/klib")

    val standardLibrary: Path = distribution.resolve("common/stdlib")

    fun find(name: String): Path = distribution.resolve("platform/mingw_x64/org.jetbrains.kotlin.native.platform.$name")

    fun all(): List<Path> {
        val directory = distribution.resolve("platform/mingw_x64")
        return if (directory.isDirectory()) directory.listDirectoryEntries().filter { it.isDirectory() }.sorted() else emptyList()
    }
}
