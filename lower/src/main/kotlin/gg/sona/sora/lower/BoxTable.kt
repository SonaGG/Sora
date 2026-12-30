package gg.sona.sora.lower

import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirType
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class BoxTable(private val program: ProgramLowering) {
    private val functions = HashMap<ValueKind, Int>()
    private val tables = LinkedHashMap<ValueKind, Int>()

    val booleans: Int by lazy {
        val type = program.classes.box(Representation.BOOLEAN).typeInfo
        val bytes = ByteBuffer.allocate(2 * BOX_SIZE).order(ByteOrder.LITTLE_ENDIAN).put(BOX_SIZE + ObjectLayout.HEADER_SIZE, 1)
        val relocations = List(2) { Relocation(it * BOX_SIZE, type, RelocationKind.GLOBAL_32) }
        program.module.add(MirGlobal("boxes:Boolean", bytes.array(), BOX_SIZE, isConstant = true, isExported = false, relocations, isObject = true))
    }

    fun function(representation: Representation): Int? {
        val kind = representation.kind
        if (representation.valueClass != null || kind !in FIRST) return null
        return functions.getOrPut(kind) {
            val signature = Signature(listOf(representation), Representation.REFERENCE)
            val scope = program.resolver.classNamed("kotlin", checkNotNull(kind.className)).scope
            program.lowered("box:${kind.className}", signature, scope, isShared = true) { thunks.box(representation, FIRST.getValue(kind), table(kind)) }
        }
    }

    fun isBoxing(function: Int): Boolean = functions.containsValue(function)

    fun fill(function: Int) {
        val body = program.module.functions[function].undefined()
        val builder = MirBuilder(body)
        builder.startBlock()
        for ((kind, table) in tables) {
            if (program.module.functions[functions.getValue(kind)].isEmptied) continue
            val type = builder.globalAddress(program.classes.box(Representation(kind)).typeInfo)
            val first = builder.const(MirType.I32, FIRST.getValue(kind).toLong())
            builder.call(program.runtime.fillBoxes, MirType.VOID, builder.objectAddress(table), type, first)
        }
        builder.ret()
        body.trim()
        program.module.replace(function, body)
    }

    private fun table(kind: ValueKind): Int = tables.getOrPut(kind) {
        program.module.add(MirGlobal("boxes:${kind.className}", ByteArray(COUNT * BOX_SIZE), BOX_SIZE, isConstant = false, isExported = false, isObject = true))
    }

    companion object {
        const val BOX_SIZE = 16
        const val COUNT = 256
        private val FIRST = mapOf(ValueKind.BYTE to -128, ValueKind.SHORT to -128, ValueKind.CHAR to 0, ValueKind.INT to -128, ValueKind.LONG to -128)
    }
}
