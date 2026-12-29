package gg.sona.sora.bench

import gg.sona.sora.mir.IntBuffer
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirModule
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.HexFormat

internal class ModuleDigest private constructor() {
    private val digest = MessageDigest.getInstance("SHA-256")

    private fun add(text: String) {
        val bytes = text.encodeToByteArray()
        add(bytes.size)
        digest.update(bytes)
    }

    private fun add(value: Int) = digest.update(ByteBuffer.allocate(Int.SIZE_BYTES).putInt(0, value))

    private fun add(buffer: IntBuffer) {
        add(buffer.size)
        val bytes = ByteBuffer.allocate(buffer.size * Int.SIZE_BYTES)
        bytes.asIntBuffer().put(buffer.array(), 0, buffer.size)
        digest.update(bytes)
    }

    private fun add(function: MirFunction) {
        add("${function.name} ${function.returnType} ${function.parameterTypes} ${function.flags} ${function.origin} ${function.identity}")
        val sources = function.sources
        val buffers = listOf(function.heads, function.first, function.second, function.third, function.blockStarts, function.extra, function.locations)
        (buffers + listOfNotNull(sources?.scopes, sources?.positions)).forEach(::add)
    }

    private fun add(global: MirGlobal) {
        add("${global.name} ${global.alignment} ${global.isConstant} ${global.isExported} ${global.isObject} ${global.hasIdentity}")
        add(global.bytes.size)
        digest.update(global.bytes)
        for (relocation in global.relocations) add("${relocation.offset} ${relocation.kind} ${relocation.target}")
    }

    companion object {
        private const val LENGTH = 8

        fun of(module: MirModule): String = ModuleDigest().run {
            module.functions.forEach(::add)
            module.globals.forEach(::add)
            module.symbols.names.forEach(::add)
            HexFormat.of().formatHex(digest.digest(), 0, LENGTH)
        }
    }
}
