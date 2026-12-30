package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

class ObjectLayout(
    val name: String,
    private val size: Int,
    val referenceOffsets: List<Int> = emptyList(),
    val elementSize: Int = 0,
    val elementsAreReferences: Boolean = false,
    private val elementMask: Int = 0,
    val isWeak: Boolean = false,
    private val foreignTraits: Int = 0,
) {
    val instanceSize: Int = if (elementSize == 0) maxOf(size, SMALLEST_OBJECT) else size

    fun weak(): ObjectLayout = ObjectLayout(name, instanceSize, referenceOffsets, isWeak = true)

    val isForeign: Boolean get() = foreignTraits != 0

    fun foreign(isSubclass: Boolean = false): ObjectLayout =
        ObjectLayout(name, size + Long.SIZE_BYTES, referenceOffsets, foreignTraits = if (isSubclass) FOREIGN or FOREIGN_SUBCLASS else FOREIGN)

    private fun traits(neverSuspends: Boolean): Byte {
        val flags = listOf(
            elementsAreReferences to ELEMENTS_ARE_REFERENCES,
            isWeak to WEAK,
            neverSuspends to NEVER_SUSPENDS,
            (elementMask != 0) to ELEMENTS_HOLD_REFERENCES,
        )
        return flags.filter { it.first }.fold(foreignTraits) { traits, flag -> traits or flag.second }.toByte()
    }

    fun typeInfo(
        id: Int = 0,
        methods: List<Int> = emptyList(),
        symbol: String? = null,
        nameObject: Int? = null,
        packageLength: Int = 0,
        instances: List<IntRange>? = null,
        neverSuspends: Boolean = false,
    ): MirGlobal {
        val masks = if (elementMask == 0) 0 else 1
        val words = methods.size + referenceOffsets.size + masks + if (instances == null) 0 else 1 + 2 * instances.size
        val bytes = ByteBuffer.allocate(TABLE_OFFSET + words * Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(id).putInt(instanceSize)
        bytes.put(elementSize.toByte()).put(traits(neverSuspends)).putShort(packageLength.toShort())
        bytes.putInt(referenceOffsets.size).putInt(methods.size).putInt(0)
        repeat(methods.size) { bytes.putInt(0) }
        referenceOffsets.forEach(bytes::putInt)
        if (elementMask != 0) bytes.putInt(elementMask)
        if (instances != null) {
            bytes.putInt(instances.size)
            for (range in instances) bytes.putInt(range.first).putInt(range.last)
        }
        val name = listOfNotNull(nameObject?.let { Relocation(NAME_OFFSET, it, RelocationKind.GLOBAL_32) })
        val relocations = name + methods.withIndex().filter { it.value != NO_METHOD }.map { (slot, function) ->
            Relocation(TABLE_OFFSET + slot * Int.SIZE_BYTES, function, RelocationKind.FUNCTION_32)
        }
        return MirGlobal(symbol ?: "type:${this.name}", bytes.array(), ALIGNMENT, isConstant = true, isExported = symbol != null, relocations, hasIdentity = true)
    }

    companion object {
        const val ALIGNMENT = 8
        const val HEADER_SIZE = 8
        const val TRAITS_OFFSET = 9
        const val TABLE_OFFSET = 24
        private const val ELEMENTS_ARE_REFERENCES = 1
        private const val WEAK = 2
        const val NEVER_SUSPENDS = 4
        const val FOREIGN = 8
        private const val FOREIGN_SUBCLASS = 16
        private const val ELEMENTS_HOLD_REFERENCES = 32
        const val SMALLEST_OBJECT = 16
        private const val NAME_OFFSET = 20
        const val NO_METHOD = -1
    }
}
