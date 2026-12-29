package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class ArrayTable(private val program: ProgramLowering) {
    private val allocators = arrayOfNulls<Int>(ArrayType.entries.size)
    private val empty = arrayOfNulls<Int>(ArrayType.entries.size)

    val typeInfo: Int? get() = allocators[ArrayType.Array.ordinal]?.let { program.classes.array(ArrayType.Array).typeInfo }

    val emptyObject: Int? get() = empty[ArrayType.Array.ordinal]

    fun allocatorOf(type: ArrayType): Int? = allocators[type.ordinal]

    fun allocator(type: ArrayType): Int = allocators[type.ordinal] ?: run {
        val function = MirFunction("array:${type.name}", MirType.REF, listOf(MirType.I32), FunctionFlag.MANAGED.mask)
        val index = program.module.add(function)
        allocators[type.ordinal] = index
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, program.runtime)
        heap.startBlock()
        val info = program.classes.array(type)
        heap.allocateArray(info.typeInfo, info.layout, builder.parameter(0), program.throwers.of("IllegalArgumentException"))
        index
    }

    fun empty(type: ArrayType): Int = empty[type.ordinal]
        ?: program.classes.emptyArray(type).also { empty[type.ordinal] = it }
}
