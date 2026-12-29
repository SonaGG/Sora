package gg.sona.sora.lower

import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer

internal class EvaluatedMemory(private val program: ProgramLowering, private val owners: Map<Int, Int>, private val isDone: (Int) -> Boolean) {
    private val globals = program.module.globals
    private val arrays = ArrayType.entries.associateBy { type -> program.arrays.allocatorOf(type)?.let { program.classes.array(type).typeInfo } }
    private val known = HashMap<Int, EvaluatedObject>()
    private var allocated = 0
    val changed = LinkedHashSet<EvaluatedObject>()

    fun of(global: Int): EvaluatedObject = known.getOrPut(global) {
        val source = globals[global]
        val type = if (source.isObject) source.relocations.firstOrNull { it.offset == 0 }?.target ?: EvaluatedObject.NONE else EvaluatedObject.NONE
        EvaluatedObject(source.bytes.copyOf(), type, program.fields.shape(type), arrays[type], global, owners[global] ?: EvaluatedObject.NONE)
    }

    fun create(type: Int, owner: Int): EvaluatedObject {
        val shape = program.fields.shape(type) ?: throw EvaluationFailure("creates ${globals[type].name}")
        if (globals[type].name.startsWith(WEAK)) throw EvaluationFailure("creates ${globals[type].name}")
        return allocate(shape.layout.instanceSize, type, shape, null, owner)
    }

    fun createArray(type: ArrayType, count: Long, owner: Int): EvaluatedObject {
        if (count !in 0..LARGEST) throw EvaluationFailure("creates a large array")
        val size = type.dataOffset + count.toInt() * type.element.size + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        val result = allocate(size, program.classes.array(type).typeInfo, null, type, owner)
        result.bytes.putInt(ArrayType.LENGTH_OFFSET, count.toInt())
        return result
    }

    private fun allocate(size: Int, type: Int, shape: ClassShape?, array: ArrayType?, owner: Int): EvaluatedObject {
        allocated += size
        if (allocated > LARGEST) throw EvaluationFailure("creates too many objects")
        return EvaluatedObject(ByteArray(size), type, shape, array, owner = owner).also { it.references[0] = of(type) }
    }

    fun load(address: EvaluatedValue, type: MirType, current: Int): EvaluatedValue {
        val target = address.target ?: throw EvaluationFailure("reads unknown memory")
        val offset = place(address, target, size(type))
        if (!isReadable(target, offset, current)) throw EvaluationFailure("reads ${describe(target)} at $offset")
        val reference = reference(target, offset)
        if (reference != null) return EvaluatedValue(0, reference)
        if (type == MirType.REF || type == MirType.NARROW) return EvaluatedValue.ZERO
        return EvaluatedValue(ConstantFolder.normalize(type, read(target.bytes, offset, size(type))))
    }

    fun store(address: EvaluatedValue, value: EvaluatedValue, type: MirType, current: Int) {
        val target = address.target ?: throw EvaluationFailure("writes unknown memory")
        val offset = place(address, target, size(type))
        if (target.owner != current || target.isSealed || offset < ObjectLayout.HEADER_SIZE) throw EvaluationFailure("writes ${describe(target)}")
        changed.add(target)
        if (type == MirType.REF || type == MirType.NARROW) {
            if (value.bits != 0L || value.function != EvaluatedValue.NONE) throw EvaluationFailure("stores an unusual reference")
            target.references[offset] = value.target
            return
        }
        if (!value.isNumber) throw EvaluationFailure("stores an address")
        when (size(type)) {
            1 -> target.bytes.put(offset, value.bits.toByte())
            2 -> target.bytes.putShort(offset, value.bits.toShort())
            4 -> target.bytes.putInt(offset, value.bits.toInt())
            else -> target.bytes.putLong(offset, value.bits)
        }
    }

    fun reference(target: EvaluatedObject, offset: Int): EvaluatedObject? {
        if (offset in target.references || target.global == EvaluatedObject.NONE) return target.references[offset]
        val relocation = globals[target.global].relocations.firstOrNull { it.offset == offset } ?: return null
        if (relocation.kind == RelocationKind.FUNCTION_32) throw EvaluationFailure("reads a method table")
        return of(relocation.target)
    }

    fun seal(owner: Int, created: List<EvaluatedObject>) {
        created.forEach { it.isSealed = true }
        for ((global, holder) in owners) if (holder == owner) of(global).isSealed = true
    }

    private fun isReadable(target: EvaluatedObject, offset: Int, current: Int): Boolean {
        if (target.global != EvaluatedObject.NONE && !globals[target.global].isObject || target.type == EvaluatedObject.NONE) return false
        if (target.global != EvaluatedObject.NONE && globals[target.global].isConstant) return true
        if (target.owner == current && !target.isSealed) return true
        if (target.owner != EvaluatedObject.NONE && !target.isSealed && !isDone(target.owner)) return false
        val isHeader = offset < ObjectLayout.HEADER_SIZE || target.array != null && offset == ArrayType.LENGTH_OFFSET
        return isHeader || target.slot(offset)?.declaration?.field?.isFinal == true
    }

    private fun place(address: EvaluatedValue, target: EvaluatedObject, size: Int): Int {
        if (address.bits < 0 || address.bits + size > target.size) throw EvaluationFailure("leaves ${describe(target)}")
        return address.bits.toInt()
    }

    private fun describe(target: EvaluatedObject): String = globals[if (target.global == EvaluatedObject.NONE) target.type else target.global].name

    private fun read(bytes: ByteBuffer, offset: Int, size: Int): Long = when (size) {
        1 -> bytes.get(offset).toLong()
        2 -> bytes.getShort(offset).toLong()
        4 -> bytes.getInt(offset).toLong()
        else -> bytes.getLong(offset)
    }

    private fun size(type: MirType): Int = when (type) {
        MirType.I1, MirType.I8 -> 1
        MirType.I16 -> 2
        MirType.I32, MirType.F32, MirType.NARROW -> 4
        MirType.I64, MirType.F64 -> 8
        else -> throw EvaluationFailure("accesses a $type")
    }

    private companion object {
        const val LARGEST = 4_096
        const val WEAK = "type:kotlin.native.ref"
    }
}
