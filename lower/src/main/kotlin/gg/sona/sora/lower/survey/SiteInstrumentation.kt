package gg.sona.sora.lower.survey

import gg.sona.sora.lower.ArrayType
import gg.sona.sora.lower.ProgramLowering
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class SiteInstrumentation(private val program: ProgramLowering) {
    private val module = program.module
    private val table = module.add(table(0))
    private var count = 0

    fun count(function: MirFunction, call: Int, type: Int, array: ArrayType?): Int {
        val id = count++
        val callee = function.first[call]
        if (callee == program.runtime.create) {
            val size = function.extra[function.second[call] + 1]
            function.replaceWithConstant(size, function.first[size].toLong() or (id + 1L shl Int.SIZE_BITS))
        } else {
            val size = if (array == null) instanceSize(module.globals[type].bytes) else 0
            function.redirect(call, counting(id, callee, size, array))
        }
        return id
    }

    fun complete() {
        module.replace(table, table(count))
        val writer = module.add(MirFunction("sora_report_sites", MirType.VOID, listOf(MirType.PTR, MirType.I32), FunctionFlag.NO_SAFEPOINT.mask))
        val builder = MirBuilder(module.functions[program.siteReport])
        builder.startBlock()
        builder.call(writer, MirType.VOID, builder.globalAddress(table), builder.const(MirType.I32, count.toLong()))
        builder.ret()
    }

    private fun counting(id: Int, callee: Int, size: Int, array: ArrayType?): Int {
        val source = module.functions[callee]
        val result = MirFunction("counted:$id", source.returnType, source.parameterTypes, FunctionFlag.MANAGED.mask)
        val builder = MirBuilder(result)
        builder.startBlock()
        add(builder, id, 0, builder.const(MirType.I64, 1))
        add(builder, id, 1, if (array == null) builder.const(MirType.I64, size.toLong()) else sizeOf(builder, array))
        builder.ret(builder.call(callee, MirType.REF, *IntArray(source.parameterTypes.size, builder::parameter)))
        result.trim()
        return module.add(result).also { program.identify(it, "counted", id) }
    }

    private fun sizeOf(builder: MirBuilder, array: ArrayType): Int {
        val length = builder.convert(MirOp.ZEXT, builder.parameter(0), MirType.I64)
        val elements = builder.binary(MirOp.MUL, length, builder.const(MirType.I64, array.element.size.toLong()))
        val padded = builder.binary(MirOp.ADD, elements, builder.const(MirType.I64, array.dataOffset + ALIGNMENT - 1L))
        return builder.binary(MirOp.AND, padded, builder.const(MirType.I64, -ALIGNMENT.toLong()))
    }

    private fun add(builder: MirBuilder, id: Int, word: Int, value: Int) {
        builder.atomicAdd(builder.offset(builder.globalAddress(table), (id * WORDS + word) * Long.SIZE_BYTES), value)
    }

    private fun instanceSize(type: ByteArray): Int = ByteBuffer.wrap(type).order(ByteOrder.LITTLE_ENDIAN).getInt(Int.SIZE_BYTES)

    private fun table(count: Int) = MirGlobal(NAME, ByteArray(maxOf(count, 1) * WORDS * Long.SIZE_BYTES), Long.SIZE_BYTES, isConstant = false, isExported = true)

    private companion object {
        const val NAME = "sora_site_counts"
        const val WORDS = 2
        const val ALIGNMENT = 8
    }
}
