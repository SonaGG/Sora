package gg.sona.sora.lower.flattening

import gg.sona.sora.lower.Representation
import gg.sona.sora.lower.RuntimeSymbols
import gg.sona.sora.mir.ControlFlow
import gg.sona.sora.mir.FunctionCloner
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class FunctionFlattener(private val index: Int, private val source: MirFunction, private val plan: FlatPlan, runtime: RuntimeSymbols) {
    private val layouts = plan.layouts
    private val result = plan.resultOf(index)
    private val received = source.parameterTypes.indices.map { plan.receivedBy(index, it) }
    private val target = MirFunction(
        source.name,
        if (result == null) source.returnType else MirType.TUPLE,
        source.parameterTypes.indices.flatMap { position -> received[position]?.let { layouts.leavesOf(it).map { leaf -> leaf.type } } ?: listOf(source.parameterTypes[position]) },
        source.flags,
        source.copies,
        if (result == null) source.results else layouts.leavesOf(result).map { if (it.isReference) MirType.NARROW else it.type },
    )
    private val builder = MirBuilder(target)
    private val flow = ControlFlow(source)
    private val cloner = FunctionCloner(flow, target)
    private val emitter = FlatEmitter(target, builder, layouts, runtime)
    private val checks = RedundantBarriers(flow, layouts, runtime).find()
    private val leaves = HashMap<Int, FlatValue>()
    private val merges = MergedLeaves(source, builder)
    private val calls = HashMap<Int, Int>()
    private val boxed = HashSet<Int>()

    val origins = ArrayList<Int>()

    fun rewrite(): MirFunction {
        target.origin = source.origin
        target.identity = source.identity
        for (block in 0..<flow.blockCount) findMerges(block)
        for (block in 0..<flow.blockCount) {
            cloner.enter(block, builder.startBlock())
            if (block == 0) receive()
            var isStarting = true
            for (instruction in flow.start(block)..<flow.end(block)) {
                if (isStarting && source.op(instruction) != MirOp.PHI) {
                    calls[block]?.let { unpack(it, cloner[it]) }
                    isStarting = false
                }
                if (instruction == flow.terminator(block)) supply(block)
                copy(instruction)
            }
            cloner.leave(block, builder.nextBlock - 1)
        }
        cloner.finish { _, value -> cloner[value] }
        merges.complete(cloner)
        target.trim()
        return target
    }

    private fun findMerges(block: Int) {
        var instruction = flow.start(block)
        while (source.op(instruction) == MirOp.PHI) {
            plan.mergedAt(index, instruction)?.let { merges.expect(instruction, it) }
            instruction++
        }
    }

    private fun receive() {
        var next = 0
        for ((position, content) in received.withIndex()) {
            val count = content?.let(layouts::leavesOf)?.size ?: 1
            if (content == null) cloner[position] = builder.parameter(next) else leaves[position] = FlatValue(content, IntArray(count) { builder.parameter(next + it) })
            repeat(count) { origins.add(if (content == null) position else NO_ORIGIN) }
            next += count
        }
    }

    private fun supply(block: Int) = merges.supply(block) { phi, value ->
        val content = checkNotNull(merges.contentOf(phi))
        if (plan.isNullable(index, phi)) optional(value, content) else leavesOf(value, content)
    }

    private fun optional(value: Int, content: FlatContent): IntArray {
        val root = FlatUses.rootOf(source, value)
        if (source.op(root) == MirOp.NULL) return layouts.leavesOf(content).map(emitter::zero).toIntArray() + builder.const(MirType.I1, 0)
        val presence = leaves[root]?.presence ?: FlatValue.ALWAYS
        return leavesOf(value, content) + if (presence == FlatValue.ALWAYS) builder.const(MirType.I1, 1) else presence
    }

    private fun merge(phi: Int, content: FlatContent) {
        val parts = layouts.leavesOf(content)
        if (!plan.isNullable(index, phi)) return leaves.set(phi, FlatValue(content, merges.create(phi, parts)))
        val created = merges.create(phi, parts + Representation.BOOLEAN)
        leaves[phi] = FlatValue(content, created.copyOf(parts.size), created.last())
    }

    private fun copy(instruction: Int) {
        if (source.sources != null) target.location = source.locations[instruction]
        when (source.op(instruction)) {
            MirOp.PHI -> merges.contentOf(instruction)?.let { merge(instruction, it) } ?: cloner.copy(instruction)
            MirOp.SELECT -> plan.mergedAt(index, instruction)?.let { select(instruction, it) } ?: cloner.copy(instruction)
            MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN, MirOp.OFFSET -> if (!isVirtual(source.first[instruction]) || isBoxed(source.first[instruction])) cloner.copy(instruction)
            MirOp.LOAD -> load(instruction)
            MirOp.STORE -> store(instruction)
            MirOp.ICMP -> compare(instruction)
            MirOp.RET -> if (result == null) cloner.copy(instruction) else builder.ret(emitter.pack(leavesOf(source.first[instruction], result)))
            MirOp.CALL, MirOp.INVOKE -> if (plan.isChanged(source, instruction)) call(instruction) else cloner.copy(instruction)
            else -> cloner.copy(instruction)
        }
    }

    private fun select(instruction: Int, content: FlatContent) {
        val whenTrue = leavesOf(source.second[instruction], content)
        val whenFalse = leavesOf(source.third[instruction], content)
        leaves[instruction] = FlatValue(content, IntArray(whenTrue.size) { builder.select(cloner[source.first[instruction]], whenTrue[it], whenFalse[it]) })
    }

    private fun load(load: Int) {
        val address = source.first[load]
        val holder = if (source.op(address) == MirOp.OFFSET) source.first[address] else address
        val number = FlatFields.fieldAt(source, address)
        val field = layouts.field(number)
        val held = if (address != holder) leaves[FlatUses.rootOf(source, holder)] else null
        when {
            held != null && number != 0 -> {
                val own = held.leaves.sliceArray(layouts.rangeOf(held.content, number))
                if (field != null) hold(load, FlatValue(field.content, own)) else cloner[load] = if (source.type(load) == MirType.NARROW) builder.encode(own.single()) else own.single()
            }
            field != null -> hold(load, FlatValue(field.content, emitter.read(cloner[holder], field)))
            else -> cloner.copy(load)
        }
    }

    private fun store(store: Int) {
        val address = source.first[store]
        val field = layouts.field(FlatFields.fieldAt(source, address)) ?: return Unit.also { cloner.copy(store) }
        emitter.write(cloner[source.first[address]], field, leavesOf(source.second[store], field.content))
    }

    private fun compare(comparison: Int) {
        val left = source.first[comparison]
        val right = source.second[comparison]
        val compared = leaves[FlatUses.rootOf(source, if (source.op(right) == MirOp.NULL) left else right)]
        cloner[comparison] = when {
            comparison in checks -> builder.const(MirType.I1, 1)
            compared != null && (source.op(left) == MirOp.NULL || source.op(right) == MirOp.NULL) -> isPresent(compared, source.detail(comparison) == IntPredicate.NE.ordinal)
            else -> cloner.copy(comparison)
        }
    }

    private fun isPresent(value: FlatValue, expected: Boolean): Int {
        val result = builder.const(MirType.I1, if (expected) 1 else 0)
        return if (value.presence == FlatValue.ALWAYS) result else builder.compare(IntPredicate.EQ, value.presence, result)
    }

    private fun call(call: Int) {
        val callee = source.first[call]
        val arguments = (0..<source.third[call]).flatMap { position ->
            val argument = source.extra[source.second[call] + position]
            plan.receivedBy(callee, position)?.let { leavesOf(argument, it).asList() } ?: listOf(cloner[argument])
        }
        val isFlat = plan.resultOf(callee) != null
        val copy = cloner.call(call, arguments.toIntArray(), if (isFlat) MirType.TUPLE else source.type(call))
        if (!isFlat) return
        if (source.op(call) == MirOp.CALL) unpack(call, copy) else calls[source.extra[source.second[call] + source.third[call]]] = call
    }

    private fun unpack(call: Int, copy: Int) {
        if (source.sources != null) target.location = source.locations[call]
        val content = checkNotNull(plan.resultOf(source.first[call]))
        hold(call, FlatValue(content, emitter.unpack(copy, content)))
    }

    private fun hold(instruction: Int, value: FlatValue) {
        leaves[instruction] = value
        if (!plan.isBoxed(index, instruction)) return
        val box = emitter.box(value.content, value.leaves)
        cloner[instruction] = if (source.type(instruction) == MirType.NARROW) builder.encode(box) else box
        boxed.add(instruction)
    }

    private fun leavesOf(value: Int, content: FlatContent): IntArray = leaves[FlatUses.rootOf(source, value)]?.leaves
        ?: emitter.leavesOf(if (source.type(value) == MirType.NARROW) builder.decode(cloner[value]) else cloner[value], content)

    private fun isVirtual(value: Int): Boolean = FlatUses.rootOf(source, value) in leaves

    private fun isBoxed(value: Int): Boolean = FlatUses.rootOf(source, value) in boxed

    companion object {
        const val NO_ORIGIN = -1
    }
}
