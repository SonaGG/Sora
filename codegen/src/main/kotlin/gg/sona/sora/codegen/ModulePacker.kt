package gg.sona.sora.codegen

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirModule
import java.lang.foreign.Arena
import java.lang.foreign.MemorySegment
import java.lang.foreign.ValueLayout

internal class ModulePacker(private val module: MirModule) {
    private val name = module.name.encodeToByteArray()
    private val functionNames = Array(module.functions.size) { module.functions[it].name.encodeToByteArray() }
    private val globalNames = Array(module.globals.size) { module.globals[it].name.encodeToByteArray() }
    private val symbols = module.symbols.names.map(String::encodeToByteArray)
    private lateinit var segment: MemorySegment
    private var position = 0L

    fun pack(arena: Arena): MemorySegment {
        segment = arena.allocate(size(), Int.SIZE_BYTES.toLong())
        word(MAGIC)
        word(VERSION)
        bytes(name)
        word(symbols.size)
        symbols.forEach(::bytes)
        word(module.globals.size)
        word(module.functions.size)
        module.globals.forEachIndexed(::global)
        module.functions.forEachIndexed(::function)
        return segment
    }

    private fun global(index: Int, global: MirGlobal) {
        bytes(globalNames[index])
        word((if (global.isConstant) 1 else 0) or (if (global.isExported) 2 else 0) or (if (global.isObject) 4 else 0))
        word(global.alignment)
        bytes(global.bytes)
        word(global.relocations.size)
        for (relocation in global.relocations) {
            word(relocation.offset)
            word(relocation.target)
            word(relocation.kind.ordinal)
        }
    }

    private fun function(index: Int, function: MirFunction) {
        bytes(functionNames[index])
        word(function.flags)
        word(function.returnType.ordinal)
        word(function.parameterTypes.size)
        word(function.copies.size)
        word(function.heads.size)
        word(function.blockStarts.size)
        word(function.extra.size)
        for (type in function.parameterTypes) word(type.ordinal)
        for (copy in function.copies) {
            word(copy.parameter)
            word(copy.size)
            word(copy.alignment)
        }
        words(function.heads)
        words(function.first)
        words(function.second)
        words(function.third)
        words(function.blockStarts)
        words(function.extra)
        val sources = function.sources
        word(sources?.scopes?.size ?: 0)
        if (sources == null) return
        word(sources.positions.size)
        words(sources.scopes)
        words(sources.positions)
        words(function.locations)
    }

    private fun size(): Long {
        var words = 5L + paddedWords(name) + symbols.sumOf { 1 + paddedWords(it) }
        module.globals.forEachIndexed { index, global ->
            words += 5 + paddedWords(globalNames[index]) + paddedWords(global.bytes) + global.relocations.size * 3
        }
        module.functions.forEachIndexed { index, function ->
            words += 9 + paddedWords(functionNames[index]) + function.parameterTypes.size + function.copies.size * 3
            words += function.heads.size * 4L + function.blockStarts.size + function.extra.size
            function.sources?.let { words += 1 + it.scopes.size + it.positions.size + function.locations.size }
        }
        return (words + 1) * Int.SIZE_BYTES
    }

    private fun paddedWords(bytes: ByteArray): Int = (bytes.size + 3) / Int.SIZE_BYTES

    private fun word(value: Int) {
        segment.set(ValueLayout.JAVA_INT, position, value)
        position += Int.SIZE_BYTES
    }

    private fun words(buffer: IntBuffer) {
        MemorySegment.copy(buffer.array(), 0, segment, ValueLayout.JAVA_INT, position, buffer.size)
        position += buffer.size.toLong() * Int.SIZE_BYTES
    }

    private fun bytes(value: ByteArray) {
        word(value.size)
        MemorySegment.copy(value, 0, segment, ValueLayout.JAVA_BYTE, position, value.size)
        position += paddedWords(value).toLong() * Int.SIZE_BYTES
    }

    private companion object {
        const val MAGIC = 0x534F5241
        const val VERSION = 10
    }
}
