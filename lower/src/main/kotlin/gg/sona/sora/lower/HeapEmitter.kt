package gg.sona.sora.lower

import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

class HeapEmitter(private val builder: MirBuilder, private val runtime: RuntimeSymbols) {
    var block = 0
        private set

    fun startBlock(): Int = builder.startBlock().also { block = it }

    fun isInitialized(flag: Int): Int =
        builder.compare(IntPredicate.NE, builder.load(MirType.I8, builder.globalAddress(flag), 1), builder.const(MirType.I8, 0))

    fun allocate(typeInfo: Int, layout: ObjectLayout): Int {
        val size = layout.instanceSize + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        val type = builder.globalAddress(typeInfo)
        val thread = builder.thread()
        val top = builder.load(MirType.REF, thread, POINTER_SIZE)
        val limit = builder.load(MirType.REF, builder.offset(thread, LIMIT_OFFSET), POINTER_SIZE)
        val next = builder.offset(top, size)
        val fast = builder.nextBlock
        builder.branch(builder.compare(IntPredicate.ULE, next, limit), fast, fast + 1)
        startBlock()
        builder.store(thread, next, POINTER_SIZE)
        builder.store(top, builder.addressBits(type), ObjectLayout.ALIGNMENT)
        builder.branch(fast + 2)
        startBlock()
        val slow = builder.call(runtime.allocate, MirType.REF, type, builder.const(MirType.I32, 0))
        builder.branch(fast + 2)
        startBlock()
        val result = builder.phi(MirType.REF, 2)
        builder.setIncoming(result, 0, fast, top)
        builder.setIncoming(result, 1, fast + 1, slow)
        return result
    }

    fun exception(): Int = builder.load(MirType.REF, builder.offset(builder.thread(), EXCEPTION_OFFSET), POINTER_SIZE)

    fun loadReference(holder: Int, offset: Int): Int =
        builder.decode(builder.load(MirType.I32, builder.offset(holder, offset), COMPRESSED_SIZE))

    fun initializeReference(holder: Int, offset: Int, value: Int) {
        builder.store(builder.offset(holder, offset), builder.encode(value), COMPRESSED_SIZE)
    }

    fun storeReference(holder: Int, offset: Int, value: Int) {
        initializeReference(holder, offset, value)
        val state = builder.load(MirType.I32, builder.offset(holder, STATE_OFFSET), COMPRESSED_SIZE)
        val unlogged = builder.binary(MirOp.AND, state, builder.const(MirType.I32, UNLOGGED))
        val logging = builder.nextBlock
        builder.branch(builder.compare(IntPredicate.EQ, unlogged, builder.const(MirType.I32, 0)), logging + 1, logging)
        startBlock()
        builder.call(runtime.remember, MirType.VOID, holder)
        builder.branch(logging + 1)
        startBlock()
    }

    private companion object {
        const val POINTER_SIZE = 8
        const val COMPRESSED_SIZE = 4
        const val LIMIT_OFFSET = 8
        const val EXCEPTION_OFFSET = 24
        const val STATE_OFFSET = 4
        const val UNLOGGED = 2L
    }
}
