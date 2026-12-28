package gg.sona.sora.klib

import java.lang.foreign.Arena
import java.nio.file.Path

class IrComponent internal constructor(private val storage: KlibStorage, private val directory: String) {
    internal val files by lazy {
        val segment = required("files.knf")
        ByteTable("files.knf", segment, 0, SegmentSize.of(segment, "files.knf"))
    }
    internal val declarations by lazy { table("irDeclarations.knd") }
    internal val bodies by lazy { table("bodies.knb") }
    internal val types by lazy { table("types.knt") }
    internal val signatures by lazy { table("signatures.knt") }
    internal val strings by lazy { table("strings.knt") }
    internal val debugInfo by lazy { optionalTable("debugInfo.knd") }
    internal val fileEntries by lazy { optionalTable("fileEntries.knf") }

    private val irFiles by lazy { Array(files.size) { IrFile(this, it) } }

    val fileCount: Int get() = files.size

    val byteSize: Long
        get() = TABLES.sumOf { storage.find("$directory/$it")?.byteSize() ?: 0L }

    fun file(index: Int): IrFile = irFiles[index]

    private fun table(name: String): NestedTable = checked(name, NestedTable(name, required(name)))

    private fun optionalTable(name: String): NestedTable? =
        storage.find("$directory/$name")?.let { checked(name, NestedTable(name, it)) }

    private fun required(name: String) =
        storage.find("$directory/$name") ?: throw MalformedKlibException("$storage has no $directory/$name")

    private fun checked(name: String, table: NestedTable): NestedTable {
        if (table.rowCount != fileCount) {
            throw MalformedKlibException("$directory/$name of $storage has ${table.rowCount} rows for $fileCount files")
        }
        return table
    }

    companion object {
        private val TABLES = listOf(
            "files.knf", "irDeclarations.knd", "bodies.knb", "types.knt",
            "signatures.knt", "strings.knt", "debugInfo.knd", "fileEntries.knf",
        )

        fun open(directory: Path): IrComponent {
            val path = directory.toAbsolutePath()
            return IrComponent(DirectoryStorage(path.parent, arena = Arena.ofAuto()), path.fileName.toString())
        }
    }
}
