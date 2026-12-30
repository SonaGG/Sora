package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.ClassShape
import gg.sona.sora.lower.Constructions
import gg.sona.sora.lower.FieldSlot
import gg.sona.sora.lower.ObjectLayout
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.lower.Representation
import gg.sona.sora.lower.ValueKind

internal class FlatLayouts(private val program: ProgramLowering, private val constructions: Constructions, private val plans: Map<Int, FieldPlan>) {
    private val shapes = HashMap<ClassShape, ClassShape>()
    private val moved = HashMap<Int, FieldSlot>()
    private val flat = HashMap<Int, FlatField>()
    private val growths = HashMap<Int, Int>()

    fun field(number: Int): FlatField? = flat[number]

    fun slot(slot: FieldSlot): FieldSlot = moved[slot.number] ?: slot

    fun moved(number: Int): FieldSlot? = moved[number]

    fun sizeOf(content: FlatContent): Int = aligned(content.shape.layout.instanceSize) + growthOf(content.type)

    fun growthOf(type: Int): Int = growths[type] ?: 0

    fun apply() {
        for (info in program.classes.instantiated) {
            val old = program.fields.shape(info.typeInfo) ?: continue
            val shape = shapeOf(old)
            if (shape === old) continue
            program.classes.replaceLayout(info, shape.layout)
            program.fields.replace(info.typeInfo, shape)
            growths[info.typeInfo] = aligned(shape.layout.instanceSize) - aligned(old.layout.instanceSize)
        }
    }

    fun leavesOf(content: FlatContent): List<Representation> = content.shape.all.flatMap(::leavesOf)

    fun rangeOf(content: FlatContent, number: Int): IntRange {
        var first = 0
        for (slot in content.shape.all) {
            val count = leavesOf(slot).size
            if (slot.number == number) return first..<first + count
            first += count
        }
        error("Field $number is missing in ${content.shape.name}")
    }

    private fun leavesOf(slot: FieldSlot): List<Representation> = plans[slot.number]?.let { leavesOf(it.content) } ?: listOf(slot.representation)

    private fun shapeOf(old: ClassShape): ClassShape = shapes.getOrPut(old) {
        val parent = old.parent?.let(::shapeOf)
        if (parent === old.parent && old.ownParts.none { it.number in plans }) old else rebuilt(old, parent)
    }

    private fun rebuilt(old: ClassShape, parent: ClassShape?): ClassShape {
        val fields = old.ownParts.map { slot -> slot to (plans[slot.number]?.let(::representationOf) ?: slot.representation) }
        val known = old.ownParts.filter { it.number !in plans }.associateBy { it as Any }
        val shape = ClassShape(old.name, parent, fields, program.fields, known)
        for ((slot) in fields) {
            val plan = plans[slot.number]
            val place = shape.slot(slot)
            if (plan == null) moved[slot.number] = place else place(plan, slot.number, place)
        }
        return shape
    }

    private fun place(plan: FieldPlan, number: Int, slot: FieldSlot) {
        slot.parts.forEach { constructions.inherit(it.number, number) }
        flat[number] = FlatField(plan.content, slot, isWord(plan), if (plan.isStable) Constructions.CONSTRUCTED else Constructions.CHANGING)
    }

    private fun representationOf(plan: FieldPlan): Representation = if (isWord(plan)) Representation.LONG else tuple(leavesOf(plan.content))

    private fun isWord(plan: FieldPlan): Boolean = !plan.isStable && leavesOf(plan.content).size > 1

    companion object {
        private fun aligned(size: Int): Int = size + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT

        fun tuple(leaves: List<Representation>): Representation = leaves.singleOrNull() ?: Representation(ValueKind.TUPLE, parts = leaves)

        fun fitsWord(leaves: List<Representation>): Boolean =
            leaves.size == 1 || leaves.sumOf { it.size } <= Long.SIZE_BYTES && leaves.none { it.isReference || it.kind == ValueKind.POINTER }
    }
}
