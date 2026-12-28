package gg.sona.sora.interop

import java.lang.foreign.MemorySegment

internal class MetadataFragment(val name: String, private val segment: MemorySegment) {
    private val names: MetadataNames
    private val members: IntRange
    private val classRanges = LinkedHashMap<ClassName, IntRange>()

    val packageName: String

    val isEmpty: Boolean get() = members.isEmpty() && classRanges.isEmpty()

    val classes: Set<ClassName> get() = classRanges.keys

    init {
        var strings = IntRange.EMPTY
        var qualifiedNames = IntRange.EMPTY
        var members = IntRange.EMPTY
        var packageName = ""
        val ranges = ArrayList<IntRange>()
        MetadataCursor(segment, 0..<Math.toIntExact(segment.byteSize())).readMessage { field ->
            when (field) {
                1 -> strings = range()
                2 -> qualifiedNames = range()
                3 -> members = range()
                4 -> ranges.add(range())
                PACKAGE_NAME -> packageName = text()
                else -> skip()
            }
        }
        names = MetadataNames(segment, strings, qualifiedNames)
        this.members = members
        this.packageName = packageName
        for (range in ranges) classRanges[nameOf(range)] = range
    }

    fun readClass(name: ClassName): ClassMetadata = MetadataDecoder(cursor(classRanges.getValue(name)), names).readClass()

    fun readMembers(function: (FunctionMetadata) -> Unit, property: (PropertyMetadata) -> Unit) {
        val cursor = cursor(members)
        val decoder = MetadataDecoder(cursor, names)
        cursor.readMessage { field ->
            when (field) {
                3 -> function(decoder.readFunction())
                4 -> property(decoder.readProperty())
                else -> skip()
            }
        }
    }

    private fun nameOf(range: IntRange): ClassName {
        var name = 0
        cursor(range).readMessage { field -> if (field == 3) name = int() else skip() }
        return names.className(name)
    }

    private fun cursor(range: IntRange) = MetadataCursor(segment, range)

    private companion object {
        const val PACKAGE_NAME = 173
    }
}
