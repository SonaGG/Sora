package gg.sona.sora.klib

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries

internal object RealKlibs {
    private val home = Path.of(System.getProperty("user.home"))
    private val distribution = home.resolve(".konan/kotlin-native-prebuilt-windows-x86_64-2.4.21/klib")
    private val gradleCache = home.resolve(".gradle/caches/modules-2")

    val standardLibrary: Path = distribution.resolve("common/stdlib")

    fun platform(): List<Path> {
        val directory = distribution.resolve("platform/mingw_x64")
        return if (directory.isDirectory()) directory.listDirectoryEntries().filter { it.isDirectory() }.sorted() else emptyList()
    }

    fun cached(): List<Path> {
        if (!gradleCache.exists()) return emptyList()
        return Files.walk(gradleCache).use { paths -> paths.filter { it.extension == "klib" }.sorted().toList() }
    }

    fun isWindows(path: Path): Boolean = path.toString().contains("mingw", ignoreCase = true)
}
