package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class FlatTable(private val program: ProgramLowering) {
    private val types = HashMap<Representation, FlatType>()
    private val classes = HashMap<FlatType, ClassInfo>()
    private val allocators = HashMap<FlatType, Int>()

    fun of(element: Representation): FlatType = types.getOrPut(element) { FlatType(element) }

    fun classOf(type: FlatType, declaration: Declaration): ClassInfo = classes.getOrPut(type) { program.classes.flat(type, declaration) }

    fun allocator(type: FlatType, declaration: Declaration): Int = allocators.getOrPut(type) {
        val name = "flat:${type.element.valueClass?.uniqueName ?: type.element.kind.name}"
        val function = MirFunction(name, MirType.REF, listOf(MirType.I32), FunctionFlag.MANAGED.mask)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, program.runtime)
        heap.startBlock()
        val info = classOf(type, declaration)
        heap.allocateArray(info.typeInfo, info.layout, builder.parameter(0), program.throwers.of("IllegalArgumentException"))
        program.module.add(function)
    }
}
