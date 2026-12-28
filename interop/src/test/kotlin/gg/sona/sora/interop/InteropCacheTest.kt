package gg.sona.sora.interop

import gg.sona.sora.klib.Klib
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.io.TempDir
import java.nio.file.Files
import java.nio.file.Path
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import kotlin.io.path.exists
import kotlin.io.path.listDirectoryEntries
import kotlin.io.path.name
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame

class InteropCacheTest {
    @Test
    fun ignoresOrdinaryKlibs(@TempDir directory: Path) {
        assumeTrue(PlatformKlibs.standardLibrary.exists(), "Kotlin/Native 2.4.21 is not installed")
        Klib.open(PlatformKlibs.standardLibrary).use { assertNull(InteropCache(directory.resolve("cache")).component(it)) }
        assertEquals(emptyList(), directory.listDirectoryEntries())
    }

    @Test
    fun publishesOnceForConcurrentUsers(@TempDir directory: Path) {
        val path = PlatformKlibs.find("zlib")
        assumeTrue(path.exists(), "Kotlin/Native 2.4.21 platform klibs are not installed")
        Executors.newFixedThreadPool(8).use { executor ->
            val tasks = List(16) { Callable { Klib.open(path).use { InteropCache(directory).component(it)?.fileCount } } }
            assertEquals(setOf<Int?>(3), executor.invokeAll(tasks).mapTo(HashSet<Int?>()) { it.get() })
        }
        assertEquals(1, directory.listDirectoryEntries().size)
    }

    @Test
    fun reusesStoredComponents(@TempDir directory: Path) {
        val source = PlatformKlibs.find("zlib")
        assumeTrue(source.exists(), "Kotlin/Native 2.4.21 platform klibs are not installed")
        val path = directory.resolve("zlib")
        source.toFile().copyRecursively(path.toFile())
        val store = directory.resolve("cache")
        val cache = InteropCache(store)
        Klib.open(path).use { klib ->
            val component = assertNotNull(cache.component(klib))
            assertSame(component, cache.component(klib))
            assertNotNull(InteropCache(store).component(klib))
            assertEquals(1, store.listDirectoryEntries().size)
        }
        Files.writeString(path.resolve("default/added"), "content")
        Klib.open(path).use { assertNotNull(cache.component(it)) }
        assertEquals(2, store.listDirectoryEntries().map { it.name }.distinct().size)
    }
}
