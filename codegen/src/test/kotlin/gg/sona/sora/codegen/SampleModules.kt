package gg.sona.sora.codegen

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal object SampleModules {
    fun rereadField(stability: Int, isStored: Boolean = false, callee: String = "slow"): MirModule = module(callee) { slow, builder ->
        builder.startBlock()
        val address = builder.offset(builder.parameter(0), 8)
        val before = builder.load(MirType.I64, address, 8)
        builder.call(slow, MirType.VOID)
        if (isStored) builder.store(address, builder.parameter(1), 8)
        builder.ret(builder.binary(MirOp.ADD, before, builder.load(MirType.I64, address, 8)))
    }.also { module ->
        val function = module.functions.single { !it.isDeclaration }
        for (index in 0..<function.heads.size) if (function.op(index) == MirOp.LOAD) function.keepStable(index, stability)
    }

    fun readInLoop(stability: Int): MirModule = module { slow, builder ->
        val entry = builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val one = builder.const(MirType.I64, 1)
        builder.branch(1)
        val loop = builder.startBlock()
        val sum = builder.phi(MirType.I64, 2)
        val index = builder.phi(MirType.I64, 2)
        val value = builder.load(MirType.I64, builder.offset(builder.parameter(0), 8), 8)
        builder.call(slow, MirType.VOID)
        val nextSum = builder.binary(MirOp.ADD, sum, value)
        val nextIndex = builder.binary(MirOp.ADD, index, one)
        builder.branch(builder.compare(IntPredicate.EQ, nextIndex, builder.parameter(1)), 2, 1)
        builder.startBlock()
        builder.ret(nextSum)
        builder.setIncoming(index, 0, entry, zero)
        builder.setIncoming(index, 1, loop, nextIndex)
        builder.setIncoming(sum, 0, entry, zero)
        builder.setIncoming(sum, 1, loop, nextSum)
    }.also { module ->
        val function = module.functions.single { !it.isDeclaration }
        function.keepStable((0..<function.heads.size).single { function.op(it) == MirOp.LOAD }, stability)
    }

    fun callLoop(): MirModule = module { slow, builder ->
        val entry = builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val one = builder.const(MirType.I64, 1)
        builder.branch(1)
        val loop = builder.startBlock()
        val index = builder.phi(MirType.I64, 2)
        val sum = builder.phi(MirType.I64, 2)
        builder.call(slow, MirType.VOID)
        val value = builder.load(MirType.I64, builder.offset(builder.parameter(0), 8), 8)
        val nextSum = builder.binary(MirOp.ADD, sum, value)
        val nextIndex = builder.binary(MirOp.ADD, index, one)
        builder.branch(builder.compare(IntPredicate.EQ, nextIndex, builder.parameter(1)), 2, 1)
        builder.startBlock()
        builder.ret(nextSum)
        builder.setIncoming(index, 0, entry, zero)
        builder.setIncoming(index, 1, loop, nextIndex)
        builder.setIncoming(sum, 0, entry, zero)
        builder.setIncoming(sum, 1, loop, nextSum)
    }

    fun chosenConstants(): MirModule {
        val module = MirModule("sample")
        val constants = List(6) { module.add(MirGlobal("constant$it", ByteArray(32) { _ -> it.toByte() }, 8, isConstant = true, isExported = false, isObject = true)) }
        val function = MirFunction("chosen", MirType.REF, listOf(MirType.I32), FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(function)
        val builder = MirBuilder(function)
        val entry = builder.startBlock()
        val last = constants.size + 1
        val otherwise = builder.nullRef()
        builder.switch(builder.parameter(0), last, IntArray(constants.size) { it }, IntArray(constants.size) { it + 1 })
        val chosen = constants.map { constant ->
            val block = builder.startBlock()
            val value = builder.objectAddress(constant)
            builder.branch(last)
            block to value
        }
        builder.startBlock()
        val result = builder.phi(MirType.REF, constants.size + 1)
        builder.setIncoming(result, 0, entry, otherwise)
        chosen.forEachIndexed { index, (block, value) -> builder.setIncoming(result, index + 1, block, value) }
        builder.ret(result)
        return module
    }

    fun unreachable(): MirModule = module { _, builder ->
        builder.startBlock()
        builder.unreachable()
    }

    fun foreignCalls(): MirModule {
        val module = MirModule("sample")
        val length = module.add(foreign("strlen_0", MirType.I64, listOf(MirType.PTR)))
        val print = module.add(foreign("printf_0", MirType.I32, listOf(MirType.PTR, MirType.I64, MirType.F64)))
        val run = MirFunction("run", MirType.I32, listOf(MirType.PTR), FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        builder.startBlock()
        val text = builder.parameter(0)
        val count = builder.call(length, MirType.I64, text)
        builder.ret(builder.call(print, MirType.I32, text, count, builder.convert(MirOp.SITOFP, count, MirType.F64)))
        return module
    }

    fun equalTypes(): MirModule {
        val module = MirModule("sample")
        val types = listOf("type:first", "type:second").map {
            module.add(MirGlobal(it, ByteArray(16), 16, isConstant = true, isExported = false, hasIdentity = true))
        }
        val run = MirFunction("run", MirType.I1, listOf(MirType.PTR), FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        builder.startBlock()
        val matches = types.map { builder.compare(IntPredicate.EQ, builder.parameter(0), builder.globalAddress(it)) }
        builder.ret(builder.binary(MirOp.XOR, matches[0], matches[1]))
        return module
    }

    fun objects(escapes: Boolean): MirModule {
        val module = MirModule("sample")
        val create = module.add(MirFunction("sora.new", MirType.REF, listOf(MirType.PTR, MirType.I64), 0))
        val keep = module.add(MirFunction("keep", MirType.VOID, listOf(MirType.REF), 0))
        val run = MirFunction("run", MirType.I64, listOf(MirType.PTR, MirType.I64), FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        builder.startBlock()
        val instance = builder.call(create, MirType.REF, builder.parameter(0), builder.const(MirType.I64, 24))
        val field = builder.offset(instance, 8)
        builder.store(field, builder.parameter(1), 8)
        if (escapes) builder.call(keep, MirType.VOID, instance)
        val untouched = builder.load(MirType.I64, builder.offset(instance, 16), 8)
        builder.ret(builder.binary(MirOp.ADD, builder.load(MirType.I64, field, 8), untouched))
        return module
    }

    fun branchedObjects(): MirModule {
        val module = MirModule("sample")
        val create = module.add(MirFunction("sora.new", MirType.REF, listOf(MirType.PTR, MirType.I64), 0))
        val touch = module.add(MirFunction("touch", MirType.VOID, listOf(MirType.I32), 0))
        val run = MirFunction("run", MirType.I64, listOf(MirType.PTR, MirType.I64), FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        builder.startBlock()
        val number = builder.parameter(1)
        builder.branch(builder.compare(IntPredicate.EQ, number, builder.const(MirType.I64, 0)), 1, 2)
        builder.startBlock()
        val first = builder.call(create, MirType.REF, builder.parameter(0), builder.const(MirType.I64, 16))
        builder.branch(4)
        builder.startBlock()
        builder.call(touch, MirType.VOID, builder.const(MirType.I32, 1))
        val second = builder.call(create, MirType.REF, builder.parameter(0), builder.const(MirType.I64, 16))
        builder.branch(builder.compare(IntPredicate.SLT, number, builder.const(MirType.I64, 0)), 3, 4)
        builder.startBlock()
        builder.call(touch, MirType.VOID, builder.const(MirType.I32, 2))
        builder.branch(4)
        builder.startBlock()
        val instance = builder.phi(MirType.REF, 3)
        val field = builder.offset(instance, 8)
        builder.store(field, number, 8)
        builder.ret(builder.load(MirType.I64, field, 8))
        listOf(1 to first, 2 to second, 3 to second).forEachIndexed { index, (block, value) -> builder.setIncoming(instance, index, block, value) }
        return module
    }

    fun fourSums(): MirModule {
        val module = MirModule("sample")
        val run = MirFunction("run", MirType.VOID, listOf(MirType.PTR, MirType.F32), FunctionFlag.EXPORTED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        builder.startBlock()
        val addresses = List(4) { builder.offset(builder.parameter(0), it * 4) }
        val sums = addresses.map { builder.binary(MirOp.FADD, builder.load(MirType.F32, it, 4), builder.parameter(1)) }
        addresses.zip(sums).forEach { (address, sum) -> builder.store(address, sum, 4) }
        builder.ret()
        return module
    }

    fun arraySum(count: Long?): MirModule {
        val module = MirModule("sample")
        val run = MirFunction("sum", MirType.I32, listOf(MirType.REF, MirType.I64), FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask)
        module.add(run)
        val builder = MirBuilder(run)
        val entry = builder.startBlock()
        val zero = builder.const(MirType.I64, 0)
        val none = builder.const(MirType.I32, 0)
        val limit = if (count == null) builder.parameter(1) else builder.const(MirType.I64, count)
        builder.branch(1)
        val loop = builder.startBlock()
        val index = builder.phi(MirType.I64, 2)
        val sum = builder.phi(MirType.I32, 2)
        val value = builder.load(MirType.I32, builder.index(builder.offset(builder.parameter(0), 12), index, 4), 4)
        val nextSum = builder.binary(MirOp.ADD, sum, value)
        val nextIndex = builder.binary(MirOp.ADD, index, builder.const(MirType.I64, 1))
        builder.branch(builder.compare(IntPredicate.EQ, nextIndex, limit), 2, 1)
        builder.startBlock()
        builder.ret(nextSum)
        builder.setIncoming(index, 0, entry, zero)
        builder.setIncoming(index, 1, loop, nextIndex)
        builder.setIncoming(sum, 0, entry, none)
        builder.setIncoming(sum, 1, loop, nextSum)
        return module
    }

    private fun foreign(name: String, result: MirType, parameters: List<MirType>): MirFunction =
        MirFunction("knifunptr_platform_posix_$name#0", result, parameters, FunctionFlag.FOREIGN.mask)

    fun decodeAfterCall(): MirModule = module { slow, builder ->
        builder.startBlock()
        val compressed = builder.load(MirType.NARROW, builder.parameter(0), 4)
        builder.call(slow, MirType.VOID)
        builder.ret(builder.load(MirType.I64, builder.decode(compressed), 8))
    }

    fun compressedPhiAcrossCall(): MirModule = module { slow, builder ->
        builder.startBlock()
        val early = builder.load(MirType.NARROW, builder.parameter(0), 4)
        builder.branch(builder.compare(IntPredicate.EQ, builder.parameter(1), builder.const(MirType.I64, 0)), 1, 2)
        builder.startBlock()
        builder.call(slow, MirType.VOID)
        builder.branch(3)
        builder.startBlock()
        val late = builder.load(MirType.NARROW, builder.offset(builder.parameter(0), 4), 4)
        builder.branch(3)
        builder.startBlock()
        val merged = builder.phi(MirType.NARROW, 2)
        builder.setIncoming(merged, 0, 1, early)
        builder.setIncoming(merged, 1, 2, late)
        builder.ret(builder.load(MirType.I64, builder.decode(merged), 8))
    }

    fun manyLiveReferences(count: Int): MirModule = module { slow, builder ->
        builder.startBlock()
        val references = List(count) { builder.decode(builder.load(MirType.NARROW, builder.offset(builder.parameter(0), it * 4), 4)) }
        builder.call(slow, MirType.VOID)
        builder.ret(references.map { builder.load(MirType.I64, it, 8) }.reduce { a, b -> builder.binary(MirOp.XOR, a, b) })
    }

    private fun module(callee: String = "slow", body: (Int, MirBuilder) -> Unit): MirModule {
        val module = MirModule("sample")
        val slow = module.add(MirFunction(callee, MirType.VOID, emptyList(), 0))
        val flags = FunctionFlag.EXPORTED.mask or FunctionFlag.MANAGED.mask
        val function = MirFunction("walk", MirType.I64, listOf(MirType.REF, MirType.I64), flags)
        module.add(function)
        body(slow, MirBuilder(function))
        return module
    }
}
