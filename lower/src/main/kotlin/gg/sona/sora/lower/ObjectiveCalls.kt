package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MemoryFlag
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class ObjectiveCalls(context: LoweringContext) {
    private val program = context.program
    private val builder = context.builder
    private val heap = context.heap
    private val flow = context.flow

    fun pointer(value: Int): Int = builder.call(program.objective.pointerFunction, MirType.PTR, value)

    fun retained(value: Int): Int = call("sora_objc_retained", TO_POINTER, value)

    fun toManaged(pointer: Int): Int = call("Kotlin_Interop_refFromObjC", TO_REFERENCE, pointer)

    fun adopt(pointer: Int): Int = call("sora_objc_adopt", TO_REFERENCE, pointer)

    fun release(pointer: Int) {
        call("sora_objc_release", RELEASE, pointer)
    }

    fun autoreleased(pointer: Int): Int = call("sora_objc_autorelease", BETWEEN_POINTERS, pointer)

    fun copiedBlock(block: Int): Int = call("sora_objc_block_copy", BETWEEN_POINTERS, block)

    fun blockTarget(block: Int): Int = call("sora_objc_block_target", TO_REFERENCE, block)

    fun block(function: Int, invoke: Int, encoding: Int): Int = call("sora_objc_block", CREATE_BLOCK, function, invoke, encoding)

    fun wrap(pointer: Int, type: ClassInfo): Int = call("sora_objc_wrap", WRAP, pointer, builder.globalAddress(type.typeInfo))

    fun allocate(objectClass: Int): Int = call("Kotlin_objc_allocWithZone", BETWEEN_POINTERS, objectClass)

    fun instantiate(definition: Int): Int = call("sora_objc_instantiate", TO_REFERENCE, definition)

    fun register(definition: Int, superclass: Int, protocols: Int): Int = call("sora_objc_class", REGISTER, definition, superclass, protocols)

    fun protocol(name: Int): Int = call("sora_objc_protocol", BETWEEN_POINTERS, name)

    fun isKind(value: Int, objectClass: Int): Int = call("sora_objc_is_kind", TEST, value, objectClass)

    fun conforms(value: Int, protocol: Int): Int = call("sora_objc_conforms", TEST, value, protocol)

    fun equals(left: Int, right: Int): Int = call("sora_objc_equals", EQUALS, left, right)

    fun hash(value: Int): Int = call("sora_objc_hash", HASH, value)

    fun description(value: Int): Int = call("sora_objc_description", DESCRIBE, value)

    fun loadPointer(value: Int): Int {
        val size = builder.load(MirType.I32, builder.offset(heap.typeInfo(value), SIZE_OFFSET), Int.SIZE_BYTES, MemoryFlag.INVARIANT.mask)
        val end = builder.index(value, builder.convert(MirOp.ZEXT, size, MirType.I64), 1)
        return builder.load(MirType.PTR, builder.offset(end, -Long.SIZE_BYTES), Long.SIZE_BYTES)
    }

    fun emitPointer(value: Int): Int {
        val result = flow.join(Representation.POINTER)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.nullRef(MirType.PTR))
        flow.enterFalse(isNull)
        val traits = builder.load(MirType.I8, builder.offset(heap.typeInfo(value), ObjectLayout.TRAITS_OFFSET), 1, MemoryFlag.INVARIANT.mask)
        val foreign = builder.binary(MirOp.AND, traits, builder.const(MirType.I8, ObjectLayout.FOREIGN.toLong()))
        val isConverted = flow.split(builder.compare(IntPredicate.EQ, foreign, builder.const(MirType.I8, 0)))
        flow.jump(result, call("Kotlin_Interop_refToObjC", TO_POINTER, value))
        flow.enterFalse(isConverted)
        flow.jump(result, loadPointer(value))
        return flow.place(result)
    }

    private fun call(name: String, signature: Signature, vararg arguments: Int): Int =
        flow.call(program.external(name, signature), signature.result.type, *arguments)

    private companion object {
        const val SIZE_OFFSET = 4
        val REFERENCE = Representation.REFERENCE
        val POINTER = Representation.POINTER
        val TO_POINTER = Signature(listOf(REFERENCE), POINTER)
        val TO_REFERENCE = Signature(listOf(POINTER), REFERENCE)
        val BETWEEN_POINTERS = Signature(listOf(POINTER), POINTER)
        val RELEASE = Signature(listOf(POINTER), Representation.UNIT)
        val CREATE_BLOCK = Signature(listOf(REFERENCE, POINTER, POINTER), POINTER)
        val WRAP = Signature(listOf(POINTER, POINTER), REFERENCE)
        val REGISTER = Signature(listOf(POINTER, POINTER, POINTER), POINTER)
        val TEST = Signature(listOf(REFERENCE, POINTER), Representation.BOOLEAN)
        val EQUALS = Signature(listOf(REFERENCE, REFERENCE), Representation.BOOLEAN)
        val HASH = Signature(listOf(REFERENCE), Representation.INT)
        val DESCRIBE = Signature(listOf(REFERENCE), REFERENCE)
    }
}
