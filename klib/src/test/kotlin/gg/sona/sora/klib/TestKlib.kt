package gg.sona.sora.klib

import java.nio.file.Path
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.io.path.createDirectories
import kotlin.io.path.createParentDirectories
import kotlin.io.path.outputStream
import kotlin.io.path.writeBytes

internal object TestKlib {
    private val STRINGS = listOf("sample", "pkg", "Box", "value", "<get-value>", "ORIGIN", "hidden")

    val files: Map<String, ByteArray> = mapOf(
        "default/manifest" to "unique_name=sample\nabi_version=2.4.0\ndepends=stdlib other\n".encodeToByteArray(),
        "default/targets/mingw_x64/native/cstubs.bc" to byteArrayOf(0x42, 0x43),
        "default/targets/mingw_x64/included/lib.a" to byteArrayOf(1),
        "default/ir/files.knf" to TestTables.sized(listOf(header()), packed = true),
        "default/ir/irDeclarations.knd" to nested(TestTables.declarations(mapOf(0 to declaration(0), 5 to declaration(5)))),
        "default/ir/bodies.knb" to nested(TestTables.sized(emptyList(), packed = true)),
        "default/ir/types.knt" to nested(TestTables.sized(emptyList(), packed = true)),
        "default/ir/signatures.knt" to nested(TestTables.sized(signatures(), packed = true)),
        "default/ir/debugInfo.knd" to nested(TestTables.sized(listOf("description".encodeToByteArray()), packed = false)),
        "default/ir/strings.knt" to nested(TestTables.sized(STRINGS.map { it.encodeToByteArray() }, packed = false)),
    )

    fun writeDirectory(root: Path, contents: Map<String, ByteArray> = files): Path {
        root.createDirectories()
        for ((name, bytes) in contents) root.resolve(name).createParentDirectories().writeBytes(bytes)
        return root
    }

    fun writeZip(path: Path, stored: Boolean, contents: Map<String, ByteArray> = files): Path {
        ZipOutputStream(path.outputStream().buffered()).use { zip ->
            for ((name, bytes) in contents) {
                val entry = ZipEntry(name)
                if (stored) {
                    entry.method = ZipEntry.STORED
                    entry.size = bytes.size.toLong()
                    entry.crc = CRC32().apply { update(bytes) }.value
                }
                zip.putNextEntry(entry)
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return path
    }

    private fun nested(row: ByteArray) = TestTables.sized(listOf(row), packed = false)

    private fun header() = WireWriter.message { packed(1, 0, 5).packed(3, 0, 1).field(7, 0) }

    private fun declaration(signature: Int) = WireWriter.message {
        field(2) {
            field(1) { field(1, WireWriter.symbol(SymbolKind.CLASS, signature)).field(2, 5) }
            field(2, if (signature == 0) 2 else 6)
        }
    }

    private fun signatures() = listOf(
        WireWriter.message { field(1) { packed(1, 0, 1).packed(2, 2) } },
        WireWriter.message { field(1) { packed(1, 0, 1).packed(2, 2, 3).fixed64(6, 77) } },
        WireWriter.message { field(3) { field(1, 1).field(2, 4).field(3, 78) } },
        WireWriter.message { field(7) {} },
        WireWriter.message { field(1) { packed(1, 0, 1).packed(2, 6) } },
        WireWriter.message { field(5) { field(1, 3).field(2, 4) } },
        WireWriter.message { field(1) { packed(1, 0, 1).packed(2, 6, 3).fixed64(6, 5) } },
        WireWriter.message { field(5) { field(1, 3).field(2, 6) } },
        WireWriter.message { field(2) { field(1, 2).field(2, 11) } },
        WireWriter.message { field(4, 3) },
    )
}
