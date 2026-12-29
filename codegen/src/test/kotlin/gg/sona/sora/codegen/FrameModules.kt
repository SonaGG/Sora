package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal object FrameModules {
    private const val COMPLETION_OFFSET = 8
    private const val CONTEXT_OFFSET = 12
    private const val FRAME_SIZE = 24L

    fun rarelySuspending(): MirModule = module { symbols, builder ->
        val frame = frame(symbols, builder)
        val isZero = builder.compare(IntPredicate.EQ, builder.parameter(1), builder.const(MirType.I64, 0))
        builder.branch(isZero, 1, 2)
        builder.startBlock()
        builder.call(symbols.suspend, MirType.VOID, frame)
        builder.branch(2)
        finish(symbols, builder, frame, 3)
    }

    fun alwaysSuspending(): MirModule = module { symbols, builder ->
        val frame = frame(symbols, builder)
        builder.call(symbols.suspend, MirType.VOID, frame)
        builder.branch(1)
        finish(symbols, builder, frame, 2)
    }

    fun sometimesPassed(): MirModule = module { symbols, builder ->
        val nothing = builder.nullRef()
        val frame = frame(symbols, builder)
        val isZero = builder.compare(IntPredicate.EQ, builder.parameter(1), builder.const(MirType.I64, 0))
        builder.call(symbols.suspend, MirType.VOID, builder.select(isZero, frame, nothing))
        builder.branch(1)
        finish(symbols, builder, frame, 2)
    }

    fun readingContext(): MirModule = module { symbols, builder ->
        val inherited = builder.call(symbols.context, MirType.REF, frame(symbols, builder))
        builder.ret(builder.load(MirType.I64, builder.offset(inherited, 8), 8))
    }

    private fun frame(symbols: FrameSymbols, builder: MirBuilder): Int {
        val context = builder.call(symbols.context, MirType.REF, builder.parameter(2))
        val frame = builder.call(symbols.create, MirType.REF, builder.parameter(0), builder.const(MirType.I64, FRAME_SIZE))
        builder.store(builder.offset(frame, COMPLETION_OFFSET), builder.encode(builder.parameter(2)), 4)
        builder.store(builder.offset(frame, CONTEXT_OFFSET), builder.encode(context), 4)
        return frame
    }

    private fun finish(symbols: FrameSymbols, builder: MirBuilder, frame: Int, block: Int) {
        builder.startBlock()
        builder.branch(builder.call(symbols.escaped, MirType.I1, frame), block, block + 1)
        builder.startBlock()
        builder.ret(builder.call(symbols.resume, MirType.I64, frame))
        builder.startBlock()
        builder.ret(builder.binary(MirOp.MUL, builder.parameter(1), builder.const(MirType.I64, 77)))
    }

    private fun module(build: (FrameSymbols, MirBuilder) -> Unit): MirModule {
        val module = MirModule("frames")
        fun declare(name: String, result: MirType, vararg parameters: MirType, flags: Int = 0) =
            module.add(MirFunction(name, result, parameters.toList(), flags))
        val getter = declare("getter", MirType.REF, MirType.REF)
        val managed = FunctionFlag.MANAGED.mask
        val pure = FunctionFlag.NO_INLINE.mask or FunctionFlag.PURE.mask or FunctionFlag.CONTEXT.mask
        val context = declare("context", MirType.REF, MirType.REF, flags = managed or pure)
        val reader = MirBuilder(module.functions[context])
        reader.startBlock()
        reader.ret(reader.call(getter, MirType.REF, reader.parameter(0)))
        val symbols = FrameSymbols(
            create = declare("sora.new", MirType.REF, MirType.PTR, MirType.I64),
            escaped = declare("sora.escaped", MirType.I1, MirType.REF, flags = FunctionFlag.NO_SAFEPOINT.mask),
            context = context,
            suspend = declare("suspend", MirType.VOID, MirType.REF),
            resume = declare("resume", MirType.I64, MirType.REF),
        )
        val run = MirFunction("run", MirType.I64, listOf(MirType.PTR, MirType.I64, MirType.REF), managed or FunctionFlag.EXPORTED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        builder.startBlock()
        build(symbols, builder)
        return module
    }
}
