package gg.sona.sora.interop

import gg.sona.sora.klib.MalformedKlibException
import java.lang.foreign.MemorySegment

internal class MetadataNames(segment: MemorySegment, strings: IntRange, qualifiedNames: IntRange) {
    private val strings = ArrayList<String>()
    private var parents = IntArray(256)
    private var names = IntArray(256)
    private var kinds = IntArray(256)
    private var count = 0
    private val classes: Array<ClassName?>

    init {
        MetadataCursor(segment, strings).readMessage { field -> if (field == 1) this@MetadataNames.strings.add(text()) else skip() }
        MetadataCursor(segment, qualifiedNames).readMessage { field -> if (field == 1) readName() else skip() }
        classes = arrayOfNulls(count)
    }

    fun string(index: Int): String =
        strings.getOrNull(index) ?: throw MalformedKlibException("Metadata string $index is outside a table of ${strings.size} strings")

    fun className(index: Int): ClassName {
        if (index < 0 || index >= count) throw MalformedKlibException("Metadata name $index is outside a table of $count names")
        return classes[index] ?: resolve(index).also { classes[index] = it }
    }

    private fun MetadataCursor.readName() {
        if (count == names.size) {
            parents = parents.copyOf(count * 2)
            names = names.copyOf(count * 2)
            kinds = kinds.copyOf(count * 2)
        }
        parents[count] = NO_PARENT
        kinds[count] = PACKAGE
        nested { field ->
            when (field) {
                1 -> parents[count] = int()
                2 -> names[count] = int()
                3 -> kinds[count] = int()
                else -> skip()
            }
        }
        count++
    }

    private fun resolve(index: Int): ClassName {
        var position = index
        var relativeName = ""
        while (position != NO_PARENT && kinds[position] != PACKAGE) {
            if (kinds[position] != CLASS) throw MalformedKlibException("Metadata refers to a local class")
            relativeName = if (relativeName.isEmpty()) string(names[position]) else "${string(names[position])}.$relativeName"
            position = parents[position]
        }
        var packageName = ""
        while (position != NO_PARENT) {
            packageName = if (packageName.isEmpty()) string(names[position]) else "${string(names[position])}.$packageName"
            position = parents[position]
        }
        return ClassName(packageName, relativeName)
    }

    private companion object {
        const val NO_PARENT = -1
        const val CLASS = 0
        const val PACKAGE = 1
    }
}
