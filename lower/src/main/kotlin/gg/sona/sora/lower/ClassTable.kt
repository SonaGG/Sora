package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class ClassTable(private val program: ProgramLowering) {
    private val classes = LinkedHashMap<Declaration, ClassInfo>()
    private val boxes = arrayOfNulls<ClassInfo>(Representation.entries.size)

    val string: ClassInfo by lazy { create("String", ObjectLayout("kotlin/String", 16, elementSize = 1), STRING_SYMBOL) }

    val unitObject: Int by lazy {
        val type = create("Unit", ObjectLayout("kotlin/Unit", ObjectLayout.HEADER_SIZE))
        staticObject("kotlin/Unit", type, ByteArray(ObjectLayout.HEADER_SIZE))
    }

    fun box(representation: Representation): ClassInfo = boxes[representation.ordinal] ?: run {
        val name = checkNotNull(representation.className)
        create(name, ObjectLayout("kotlin/$name", BOX_SIZE)).also { boxes[representation.ordinal] = it }
    }

    fun string(text: String): Int {
        val isWide = text.any { it.code > LATIN_LIMIT }
        val byteCount = if (isWide) text.length * Char.SIZE_BYTES else text.length
        val size = STRING_HEADER_SIZE + byteCount + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        val bytes = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putLong(0).putInt(byteCount).putInt(if (isWide) 1 else 0)
        for (character in text) if (isWide) bytes.putChar(character) else bytes.put(character.code.toByte())
        return staticObject("string", string, bytes.array())
    }

    fun complete() {
        for (type in classes.values) {
            val symbol = if (type === string) STRING_SYMBOL else null
            program.module.replace(type.typeInfo, type.layout.typeInfo(type.id, type.methods, symbol))
        }
    }

    private fun staticObject(name: String, type: ClassInfo, bytes: ByteArray): Int {
        val relocations = listOf(Relocation(0, type.typeInfo, RelocationKind.GLOBAL_32))
        return program.module.add(
            MirGlobal(name, bytes, ObjectLayout.ALIGNMENT, isConstant = true, isExported = false, relocations, isObject = true),
        )
    }

    private fun create(name: String, layout: ObjectLayout, symbol: String? = null): ClassInfo {
        val declaration = program.resolver.classNamed("kotlin", name)
        val typeInfo = program.module.add(layout.typeInfo(symbol = symbol))
        val type = ClassInfo(declaration, layout, typeInfo, classes.size + 1)
        classes[declaration] = type
        program.dispatch.add(type)
        return type
    }

    private companion object {
        const val STRING_SYMBOL = "sora_string_type"
        const val BOX_SIZE = 16
        const val STRING_HEADER_SIZE = 16
        const val LATIN_LIMIT = 0xFF
    }
}
