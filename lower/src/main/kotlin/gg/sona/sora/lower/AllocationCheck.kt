package gg.sona.sora.lower

import gg.sona.sora.lower.manual.ManualNames
import gg.sona.sora.lower.manual.PassedValues
import gg.sona.sora.lower.manual.TemporaryObjects
import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.FailingBlocks
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp

internal class AllocationCheck(private val program: ProgramLowering, private val values: ValueFlow, private val targets: Map<Int, Map<Int, Int>>) {
    private val module = program.module
    private val runtime = program.runtime
    private val arrays = ArrayType.entries.mapNotNull { type -> program.arrays.allocatorOf(type)?.let { it to type } }.toMap()
    private val report = AllocationReport(module, program.collects)
    private val pending = ArrayDeque<Int>()
    private val boxes = HashMap<Int, Int>()
    private val passed = HashMap<Int, PassedValues>()

    fun run(main: Int?): AllocationReport? {
        if (!program.collects) start(main)
        for ((index, function) in module.functions.withIndex()) {
            if (function.flags and FunctionFlag.ALLOCATION_FREE.mask != 0 && !function.isDeclaration && values.isReached(index)) visit(index, null)
        }
        if (pending.isEmpty()) return null
        val roots = pending.toList()
        while (pending.isNotEmpty()) follow(pending.removeFirst())
        if (program.collects) report.failure()?.let { throw it }
        for (index in report.functions) module.functions[index].add(FunctionFlag.ALLOCATION_FREE)
        for (index in roots) module.functions[index].run {
            remove(FunctionFlag.ALWAYS_INLINE)
            add(FunctionFlag.NO_INLINE)
        }
        if (!program.collects) TemporaryObjects(module, report.functions, runtime.create).inline()
        return report
    }

    private fun start(main: Int?) {
        if (main != null) visit(main, null)
        for ((index, function) in module.functions.withIndex()) {
            if (!function.isDeclaration && (function.flags and FunctionFlag.CALLBACK.mask != 0 || function.name == THREAD)) visit(index, null)
        }
    }

    private fun visit(function: Int, origin: CallOrigin?) {
        if (report.add(function, origin)) pending.addLast(function)
    }

    private fun follow(index: Int) {
        val function = module.functions[index]
        if (!program.collects) refuseWeak(index, function)
        val failing by lazy(LazyThreadSafetyMode.NONE) { FailingBlocks(ControlFlow(function), countsCaught = !program.collects) }
        for (instruction in 0..<function.heads.size) {
            val op = function.op(instruction)
            if (op != MirOp.CALL && op != MirOp.INVOKE) continue
            if (instruction !in failing) call(index, function, instruction)
        }
    }

    private fun call(index: Int, function: MirFunction, call: Int) {
        val callee = function.first[call]
        val target = module.functions[callee]
        val array = arrays[callee]
        when {
            callee == runtime.create || target.flags and FunctionFlag.NO_RETURN.mask != 0 -> Unit
            callee == runtime.allocate -> refuse(index, call, "creates ${createdType(function, call)}")
            array != null -> refuse(index, call, "creates kotlin/${array.name}")
            callee in targets -> dispatch(index, function, call)
            program.passedBoxes.ownedOf(callee) != null && passed(index).isPassed(call) -> function.redirect(call, checkNotNull(program.passedBoxes.ownedOf(callee)))
            program.boxes.isBoxing(callee) || program.passedBoxes.ownedOf(callee) != null -> function.redirect(call, boxes.getOrPut(callee) { forced(callee) }.also { visit(it, CallOrigin(index, call)) })
            else -> enter(index, call, callee)
        }
    }

    private fun dispatch(index: Int, function: MirFunction, call: Int) {
        reached(index, function, call).distinct().forEach { enter(index, call, it) }
    }

    private fun reached(index: Int, function: MirFunction, call: Int): Collection<Int> {
        val all = targets[function.first[call]] ?: return listOf(function.first[call])
        val types = values.types(index, function.extra[function.second[call]])
        return if (types.isUnknown) all.values else types.toList().mapNotNull(all::get)
    }

    private fun passed(index: Int): PassedValues = passed.getOrPut(index) {
        val function = module.functions[index]
        PassedValues(program.passedBoxes, index, function, runtime.reclaim) { reached(index, function, it) }
    }

    private fun enter(index: Int, call: Int, callee: Int) {
        val target = module.functions[callee]
        if (program.manualFunctions.isPermanent(callee)) return
        if (program.passedBoxes.returns(callee) && !passed(index).isFreed(call)) refuse(index, call, "keeps a number as an object")
        if (!target.isDeclaration) visit(callee, CallOrigin(index, call))
        else if (RuntimeAllocations.isPossible(target)) refuse(index, call, "calls ${target.name}, which can allocate")
    }

    private fun forced(function: Int): Int {
        val source = module.functions[function]
        val copy = source.duplicate()
        copy.add(FunctionFlag.ALWAYS_INLINE)
        return module.add(copy).also { program.identify(it, source.identity, "forced") }
    }

    private fun createdType(function: MirFunction, call: Int): String {
        val type = function.extra[function.second[call]]
        return if (function.op(type) == MirOp.GLOBAL_ADDRESS) CreatedType.describe(module.globals[function.first[type]].name) else "an object"
    }

    private fun refuse(function: Int, call: Int, action: String) {
        report.refuse(function, call, action)
    }

    private fun refuseWeak(index: Int, function: MirFunction) {
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) != MirOp.CALL || function.first[instruction] != runtime.create) continue
            if (createdType(function, instruction) == ManualNames.WEAK) refuse(index, instruction, "creates ${ManualNames.WEAK}")
        }
    }

    private companion object {
        const val THREAD = "sora_run_operation"
    }
}
