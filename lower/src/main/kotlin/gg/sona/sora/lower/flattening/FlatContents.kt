package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.ClassInfo
import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.FieldSlot
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.ValueFlow
import gg.sona.sora.lower.ValueKind

internal class FlatContents(private val program: ProgramLowering, private val values: ValueFlow, private val constructions: Constructions) {
    private val contents = HashMap<Int, FlatContent>()

    val isEmpty: Boolean get() = contents.isEmpty()

    fun find() {
        for (info in program.classes.instantiated) {
            val shape = program.fields.shape(info.typeInfo) ?: continue
            if (isPlain(info) && shape.all.size in 1..MOST_LEAVES && shape.all.all(::isFixed)) contents[info.typeInfo] = FlatContent(info.typeInfo, shape)
        }
    }

    fun remove(isObserved: (Int) -> Boolean) {
        contents.keys.removeAll(isObserved)
    }

    fun ofType(type: Int): FlatContent? = contents[type]

    fun of(function: Int, value: Int): FlatContent? = ofNullable(function, value)?.takeIf { values.isNeverNull(function, value) }

    fun ofNullable(function: Int, value: Int): FlatContent? {
        val types = values.types(function, value)
        return if (types.size == 1) contents[types[0]] else null
    }

    fun isPlain(info: ClassInfo): Boolean =
        info.symbol == null && !info.layout.name.startsWith(FRAME) && info.layout.elementSize == 0 && !info.layout.isWeak && !info.layout.isForeign && !info.name.startsWith(THROWABLE)

    private fun isFixed(slot: FieldSlot): Boolean =
        slot.representation.kind != ValueKind.VECTOR && constructions.stability(slot.number) == Constructions.CONSTRUCTED && !constructions.isMissing(slot.number)

    private companion object {
        const val MOST_LEAVES = 4
        const val FRAME = "frame:"
        const val THROWABLE = "kotlin/Throwable"
    }
}
