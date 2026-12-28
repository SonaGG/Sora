package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException

internal class FileEncoder(private val fragment: MetadataFragment, classes: (ClassName) -> ClassMetadata?) {
    private val tables = FileTables()
    private val classes = ClassEncoder(tables, classes)
    private val declarations = ElementTable()
    private var ids = IntArray(64)
    private val header = MessageWriter()

    fun encode(): EncodedFile {
        for (name in fragment.classes) if (!name.isNested) add { classes.type(it, fragment.readClass(name)) }
        fragment.readMembers(
            { function -> add { classes.function(it, function, fragment.packageName) } },
            { property -> add { classes.property(it, property, fragment.packageName) } },
        )
        writeHeader()
        return EncodedFile(
            header, declarations(), tables.bodies.encode(), tables.types.elements.encode(),
            tables.signatures.elements.encode(), tables.strings.elements.encode(),
        )
    }

    private inline fun add(write: (MessageWriter) -> Int) {
        tables.startDeclaration()
        val signature = write(declarations.writer)
        val position = declarations.commit()
        if (position == ids.size) ids = ids.copyOf(position * 2)
        ids[position] = signature
    }

    private fun writeHeader() {
        val name = tables.strings.of(fragment.name)
        header.message(1) { for (index in 0..<declarations.count) header.varint(ids[index].toLong()) }
        header.message(2) { header.int(4, name) }
        if (fragment.packageName.isNotEmpty()) header.message(3) {
            for (segment in fragment.packageName.split('.')) header.varint(tables.strings.of(segment).toLong())
        }
    }

    private fun declarations(): MessageWriter {
        val count = declarations.count
        val order = LongArray(count) { (ids[it].toLong() shl 32) or it.toLong() }
        order.sort()
        val output = MessageWriter(4 + count * ENTRY_SIZE + declarations.writer.size)
        val dataStart = 4 + count * ENTRY_SIZE
        output.bigEndian(count)
        for ((position, entry) in order.withIndex()) {
            val id = (entry ushr 32).toInt()
            if (position > 0 && (order[position - 1] ushr 32).toInt() == id) throw MalformedKlibException("${fragment.name} repeats a declaration")
            val index = entry.toInt()
            output.bigEndian(id)
            output.bigEndian(dataStart + declarations.start(index))
            output.bigEndian(declarations.end(index) - declarations.start(index))
        }
        output.raw(declarations.writer.bytes, declarations.writer.size)
        return output
    }

    private companion object {
        const val ENTRY_SIZE = 12
    }
}
