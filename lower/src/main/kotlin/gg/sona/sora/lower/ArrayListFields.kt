package gg.sona.sora.lower

internal class ArrayListFields private constructor(val type: Declaration, slots: Map<String, FieldSlot>) {
    val elements: FieldSlot = slots.getValue("backing")
    val length: FieldSlot = slots.getValue("length")
    val modifications: FieldSlot = slots.getValue("modCount")

    companion object {
        fun of(program: ProgramLowering): ArrayListFields {
            val type = program.resolver.classNamed("kotlin.collections", "ArrayList")
            return ArrayListFields(type, program.shapes.of(type).all.associateBy { it.declaration?.parent?.simpleName.orEmpty() })
        }
    }
}
