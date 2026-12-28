package gg.sona.sora.klib

import org.junit.jupiter.api.Assumptions.assumeTrue
import java.nio.file.Path
import kotlin.io.path.exists
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.fail

class RealKlibTest {
    @Test
    fun decodesTheStandardLibrary() {
        assumeStandardLibrary()
        verify("Standard library", listOf(RealKlibs.standardLibrary))
    }

    @Test
    fun decodesPlatformLibraries() {
        val paths = RealKlibs.platform()
        assumeTrue(paths.isNotEmpty(), "Kotlin/Native 2.4.21 platform klibs are not installed")
        verify("Platform libraries", paths)
    }

    @Test
    fun decodesCachedLibraries() {
        val (windows, others) = RealKlibs.cached().partition(RealKlibs::isWindows)
        assumeTrue(windows.isNotEmpty(), "The Gradle cache has no mingw klibs")
        verify("Cached mingw libraries", windows)
        verify("Other cached libraries", others)
    }

    @Test
    fun findsKnownDeclarations() {
        assumeStandardLibrary()
        Klib.open(RealKlibs.standardLibrary).use { klib ->
            val index = KlibIndex.build(assertNotNull(klib.ir))
            val hasher = SignatureHasher()
            val decoder = IrDecoder()
            for ((packageName, name, kind) in KNOWN_CLASSES) {
                hasher.hash(packageName, name, null)
                val entry = index.find(hasher)
                assertNotEquals(KlibIndex.NOT_FOUND, entry, name)
                val node = index.decode(entry, decoder)
                assertEquals(name, index.file(entry).string(decoder.tree[node, Slot.NAME]))
                assertEquals(kind, ClassFlags(decoder.tree[node, Slot.FLAGS]).kind)
            }
        }
    }

    @Test
    fun measuresTheStandardLibrary() {
        assumeStandardLibrary()
        StandardLibraryBenchmark(RealKlibs.standardLibrary).run()
    }

    private fun assumeStandardLibrary() =
        assumeTrue(RealKlibs.standardLibrary.exists(), "Kotlin/Native 2.4.21 is not installed")

    private fun verify(title: String, paths: List<Path>) {
        val statistics = KlibStatistics()
        val verifier = KlibVerifier(statistics)
        val failures = paths.mapNotNull { path ->
            try {
                Klib.open(path).use(verifier::verify)
                null
            } catch (failure: RuntimeException) {
                "$path: $failure"
            }
        }
        statistics.print(title)
        if (failures.isNotEmpty()) fail(failures.joinToString("\n", "${failures.size} klibs failed:\n"))
        assertEquals(paths.size, statistics.klibs)
    }

    private companion object {
        val KNOWN_CLASSES = listOf(
            Triple("kotlin", "Any", ClassKind.CLASS),
            Triple("kotlin", "Unit", ClassKind.OBJECT),
            Triple("kotlin.collections", "List", ClassKind.INTERFACE),
            Triple("kotlin", "LazyThreadSafetyMode", ClassKind.ENUM_CLASS),
            Triple("kotlin", "Deprecated", ClassKind.ANNOTATION_CLASS),
        )
    }
}
