package gg.sona.sora.interop

import gg.sona.sora.klib.CityHash

internal class SignatureTable(private val strings: StringTable) {
    private val table = InternTable()
    private val classes = HashMap<ClassName, Int>()
    private val externals = arrayOfNulls<Int>(ExternalFunction.entries.size)
    private val constructors = HashMap<String, Int>()
    private var fieldCount = 0

    val elements: ElementTable get() = table.elements

    fun of(type: ClassName): Int = classes.getOrPut(type) { common(type.packageName, type.relativeName, null, null, flags(type)) }

    fun entry(type: ClassName, name: String): Int = common(type.packageName, type.relativeName, name, null, flags(type))

    fun member(packageName: String, owner: ClassName?, name: String, description: String): Int =
        common(packageName, owner?.relativeName, name, CityHash.of(description), INTEROP)

    fun accessor(property: Int, name: String, description: String): Int = accessor(property, name, CityHash.of(description), INTEROP)

    fun of(function: ExternalFunction): Int = externals[function.ordinal] ?: create(function).also { externals[function.ordinal] = it }

    fun annotationConstructor(type: ClassName, description: String): Int =
        constructors.getOrPut("$type$description") { common(type.packageName, type.relativeName, "<init>", CityHash.of(description), 0) }

    fun local(index: Int): Int {
        table.writer.int(4, index)
        return table.commit()
    }

    fun field(property: Int): Int {
        table.writer.message(2) {
            table.writer.int(1, property)
            table.writer.int(2, ++fieldCount)
        }
        return table.commit()
    }

    fun typeParameter(function: Int, index: Int): Int {
        val name = strings.of("<TP>")
        table.writer.message(6) {
            table.writer.message(1) { table.writer.varint(name.toLong()) }
            table.writer.int(2, index)
        }
        val inner = table.commit()
        table.writer.message(5) {
            table.writer.int(1, function)
            table.writer.int(2, inner)
        }
        return table.commit()
    }

    private fun create(function: ExternalFunction): Int {
        val member = common(function.packageName, function.owner, function.member, function.hash, 0)
        return function.accessor?.let { accessor(member, it, function.accessorHash, 0) } ?: member
    }

    private fun accessor(property: Int, name: String, hash: Long, flags: Int): Int {
        val nameIndex = strings.of(name)
        val writer = table.writer
        writer.message(3) {
            writer.int(1, property)
            writer.int(2, nameIndex)
            writer.long(3, hash)
            if (flags != 0) writer.int(4, flags)
        }
        return table.commit()
    }

    private fun common(packageName: String, owner: String?, name: String?, hash: Long?, flags: Int): Int {
        val writer = table.writer
        writer.message(1) {
            if (packageName.isNotEmpty()) writer.message(1) { segments(packageName) }
            writer.message(2) {
                owner?.let(::segments)
                name?.let(::segments)
            }
            if (hash != null) writer.fixed64(6, hash)
            if (flags != 0) writer.int(4, flags)
        }
        return table.commit()
    }

    private fun segments(name: String) {
        var start = 0
        while (true) {
            val end = name.indexOf('.', start)
            table.writer.varint(strings.of(if (end < 0) name.substring(start) else name.substring(start, end)).toLong())
            if (end < 0) return
            start = end + 1
        }
    }

    private fun flags(type: ClassName): Int = if (type.isForeign) INTEROP else 0

    private companion object {
        const val INTEROP = 4
    }
}
