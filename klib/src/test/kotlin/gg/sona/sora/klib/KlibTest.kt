package gg.sona.sora.klib

import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import java.lang.foreign.ValueLayout

class KlibTest {
    private val directory: Path = Files.createTempDirectory("sora-klib")

    @AfterTest
    fun deleteFiles() {
        directory.toFile().deleteRecursively()
    }

    @Test
    fun opensEveryPackaging() {
        val locations = listOf(
            TestKlib.writeDirectory(directory.resolve("unpacked")),
            directory.resolve("unpacked/default"),
            TestKlib.writeZip(directory.resolve("stored.klib"), stored = true),
            TestKlib.writeZip(directory.resolve("deflated.klib"), stored = false),
        )
        for (location in locations) Klib.open(location).use(::checkSample)
    }

    @Test
    fun rejectsInvalidArchives() {
        val archive = TestKlib.writeZip(directory.resolve("valid.klib"), stored = false).readBytes()
        val broken = directory.resolve("broken.klib")
        for (length in listOf(0, 10, archive.size / 2, archive.size - 1)) {
            broken.writeBytes(archive.copyOf(length))
            assertFailsWith<MalformedKlibException> { Klib.open(broken) }
        }
        TestKlib.writeZip(broken, stored = false, mapOf("other" to ByteArray(1)))
        assertFailsWith<MalformedKlibException> { Klib.open(broken) }
    }

    @Test
    fun corruptArchivesNeverFailOtherwise() {
        val archive = TestKlib.writeZip(directory.resolve("valid.klib"), stored = false).readBytes()
        val broken = directory.resolve("broken.klib")
        for (offset in archive.indices step 5) {
            val copy = archive.copyOf()
            copy[offset] = (copy[offset].toInt() xor 0x55).toByte()
            broken.writeBytes(copy)
            try {
                Klib.open(broken).use { klib -> klib.ir?.let { KlibIndex.build(it) } }
            } catch (_: MalformedKlibException) {
                continue
            }
        }
    }

    @Test
    fun readsArchivesWithManyEntries() {
        val extra = (0..<70_000).associate { "default/resources/$it" to byteArrayOf() }
        val location = TestKlib.writeZip(directory.resolve("large.klib"), stored = false, TestKlib.files + extra)
        Klib.open(location).use {
            checkSample(it)
            assertEquals(70_000, it.list("resources").size)
        }
    }

    @Test
    fun readsSignaturesWithoutDescriptions() {
        Klib.open(TestKlib.writeDirectory(directory.resolve("unpacked"))).use { klib ->
            val file = assertNotNull(klib.ir).file(0)
            assertEquals("description", file.signatureDescription(0))
            assertNull(file.signatureDescription(IrTree.NONE))
        }
    }

    @Test
    fun parsesVersions() {
        assertEquals(AbiVersion(0, 26, 0), AbiVersion.parse("26"))
        assertEquals(true, AbiVersion.parse("1.201.0") < AbiVersion.parse("2.4.0"))
        assertFailsWith<MalformedKlibException> { AbiVersion.parse("2.x.0") }
    }

    @Test
    fun joinsTheOptionsOfTheTargetAndItsFamily() {
        val manifest = KlibManifest("linkerOpts=-la\nlinkerOpts.osx=-framework Cocoa\nlinkerOpts.linux_x64=-lb\nlinkerOpts.x64=-lc\nlinkerOpts.linux=-ld")
        val options = listOf("macos_arm64", "macos_x64", "linux_x64", "mingw_x64").associateWith { manifest.wordsFor("linkerOpts", it).joinToString(" ") }
        val expected = mapOf("macos_arm64" to "-la -framework Cocoa", "macos_x64" to "-la -lc -framework Cocoa", "linux_x64" to "-la -lb -lc -ld", "mingw_x64" to "-la -lc")
        assertEquals(expected, options)
    }

    @Test
    fun featuresFollowTheLanguageVersion() {
        fun enables(vararg lines: String) = KlibManifest(lines.joinToString("\n")).enables("Inliner", AbiVersion(2, 4, 0))
        assertEquals(false, enables("metadata_version=2.2.0"))
        assertEquals(false, enables("metadata_version=2.3.0"))
        assertEquals(true, enables("metadata_version=2.4.0"))
        assertEquals(true, enables("metadata_version=2.5.0"))
        assertEquals(true, enables("metadata_version=2.3.0", "language_features=+Other +Inliner"))
        assertEquals(false, enables("metadata_version=2.4.0", "language_features=-Inliner +Other"))
        assertEquals(false, enables("metadata_version=2.3.0", "language_features=+InlinerOfOthers"))
        assertEquals(false, enables("abi_version=2.4.0"))
    }

    private fun checkSample(klib: Klib) {
        assertEquals("sample", klib.manifest.uniqueName)
        assertEquals(AbiVersion(2, 4, 0), klib.manifest.abiVersion)
        assertEquals(listOf("stdlib", "other"), klib.manifest.dependencies)
        assertNull(klib.inlinableFunctions)
        val target = klib.targets.single()
        assertEquals("mingw_x64" to listOf("lib.a"), target.name to target.included.map { it.name })
        assertContentEquals(byteArrayOf(0x42, 0x43), target.native.single().content.toArray(ValueLayout.JAVA_BYTE))
        checkIndex(assertNotNull(klib.ir))
    }

    private fun checkIndex(component: IrComponent) {
        val index = KlibIndex.build(component)
        val file = component.file(0)
        val hasher = SignatureHasher()
        assertEquals(2 to 1, index.size to index.publicCount)
        hasher.hash("sample.pkg", "Box", null)
        assertEquals(0, index.position(index.find(hasher)))
        hasher.hash("sample.pkg", "Missing", null)
        assertEquals(KlibIndex.NOT_FOUND, index.find(hasher))
        for ((signature, position) in listOf(0 to 0, 1 to 0, 2 to 0, 5 to 1, 7 to 1, 8 to 0)) {
            assertEquals(true, hasher.hashTopLevel(file, signature))
            assertEquals(position, index.position(index.find(hasher)), "signature $signature")
        }
        assertEquals(false, hasher.hashTopLevel(file, 9))
        hasher.hash(file, 2)
        val accessor = hasher.fingerprint()
        hasher.hash("sample.pkg", "Box.value.<get-value>", 78)
        assertEquals(accessor, hasher.fingerprint())
        val decoder = IrDecoder()
        val node = index.decode(0, decoder)
        assertEquals("Box", file.string(decoder.tree[node, Slot.NAME]))
    }
}
