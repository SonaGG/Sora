package gg.sona.sora.klib

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.io.path.extension
import kotlin.io.path.isDirectory
import kotlin.io.path.listDirectoryEntries

internal object RealKlibs {
    private val home = Path.of(System.getProperty("user.home"))
    private val distribution = Path.of(System.getProperty("sora.kotlin.home"), "klib")
    private val gradleCache = home.resolve(".gradle/caches/modules-2")

    val standardLibrary: Path = distribution.resolve("common/stdlib")

    fun platform(): List<Path> {
        val directory = distribution.resolve("platform/${System.getProperty("sora.host.klib")}")
        return if (directory.isDirectory()) directory.listDirectoryEntries().filter { it.isDirectory() }.sorted() else emptyList()
    }

    fun cached(): List<Path> {
        if (!gradleCache.exists()) return emptyList()
        return Files.walk(gradleCache).use { paths -> paths.filter { it.extension == "klib" }.sorted().toList() }
    }

    fun isWindows(path: Path): Boolean = path.toString().contains("mingw", ignoreCase = true)
}
