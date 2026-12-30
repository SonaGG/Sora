package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirOp
import gg.sona.sora.mir.MirType

internal class KnownObjects(
    private val program: ProgramLowering,
    private val constructions: Constructions,
    private val targets: Map<Int, Map<Int, Int>>,
) {
    private val module = program.module
    private val functions = module.functions
    private val runtime = program.runtime
    private val stores = FieldStores(module, program.fields)
    private val constructing = HashMap<Int, List<ConstructorStore>>()
    private val held = HashMap<Int, KnownObject?>()
    private val returned = HashMap<Frame, KnownObject?>()
    private val pending = HashSet<Pair<Frame, Int>>()

    fun of(frame: Frame, value: Int): KnownObject? {
        val function = functions[frame.function]
        return when (function.op(value)) {
            MirOp.PARAM -> frame.arguments.getOrNull(function.first[value])
            MirOp.ENCODE, MirOp.DECODE, MirOp.KNOWN -> of(frame, function.first[value])
            MirOp.GLOBAL_ADDRESS -> if (function.type(value) == MirType.REF) ofGlobal(function.first[value], DEEPEST_GLOBAL) else null
            MirOp.TO_POINTER -> if (function.second[value] != 0) KnownObject(function.second[value] - 1, emptyMap()) else null
            MirOp.PHI, MirOp.SELECT -> guarded(frame, value) { merged(frame, function, value) }
            MirOp.LOAD -> guarded(frame, value) { ofField(frame, function, function.first[value]) }
            MirOp.CALL, MirOp.INVOKE -> guarded(frame, value) { ofCall(frame, function, value) }
            else -> null
        }
    }

    fun target(callee: Int, receiver: KnownObject?): Int? = receiver?.let { targets[callee]?.get(it.type) }

    private inline fun guarded(frame: Frame, value: Int, action: () -> KnownObject?): KnownObject? {
        val key = frame to value
        if (pending.size >= DEEPEST || !pending.add(key)) return null
        return try {
            action()
        } finally {
            pending.remove(key)
        }
    }

    private fun merged(frame: Frame, function: MirFunction, value: Int): KnownObject? {
        var result: KnownObject? = null
        val condition = if (function.op(value) == MirOp.SELECT) function.first[value] else NONE
        function.forEachOperand(value) { operand ->
            if (operand == condition || function.op(operand) == MirOp.NULL) return@forEachOperand
            val known = of(frame, operand) ?: return null
            result = result?.let { common(it, known) ?: return null } ?: known
        }
        return result
    }

    private fun common(first: KnownObject, second: KnownObject): KnownObject? {
        if (first == second) return first
        if (first.type != second.type) return null
        return KnownObject(first.type, first.fields.filter { (field, value) -> second.fields[field] == value })
    }

    private fun ofGlobal(global: Int, depth: Int): KnownObject? {
        val relocations = module.globals[global].relocations
        val type = relocations.firstOrNull { it.offset == 0 }?.target ?: return null
        val shape = program.fields.shape(type) ?: return KnownObject(type, emptyMap())
        val content = HashMap<Int, KnownObject>()
        if (depth > 0) for (slot in shape.all) {
            if (!slot.representation.isReference || constructions.stability(slot.number) != Constructions.CONSTRUCTED) continue
            val target = relocations.firstOrNull { it.offset == slot.offset }?.target ?: continue
            ofGlobal(target, depth - 1)?.let { content[slot.number] = it }
        }
        return KnownObject(type, content)
    }

    private fun ofField(frame: Frame, function: MirFunction, address: Int): KnownObject? {
        if (function.op(address) != MirOp.OFFSET) return null
        val field = function.third[address]
        if (field == 0 || !program.fields.isTracked(field)) return null
        if (constructions.stability(field) == Constructions.CONSTRUCTED) of(frame, function.first[address])?.fields?.get(field)?.let { return it }
        return held.getOrPut(field) {
            held[field] = null
            stores.single(field)?.let { of(Frame(it.function, emptyList()), it.value) } ?: stores.initial(field)?.let { ofGlobal(it, DEEPEST_GLOBAL) }
        }
    }

    private fun ofCall(frame: Frame, function: MirFunction, call: Int): KnownObject? {
        val callee = function.first[call]
        if (callee == runtime.create || callee == runtime.allocate) return created(frame, function, call)
        val arguments = arguments(frame, function, call)
        val target = if (callee in targets) target(callee, arguments.firstOrNull()) ?: return null else callee
        if (functions[target].isDeclaration || functions[target].returnType != MirType.REF) return null
        return returned(Frame(target, arguments))
    }

    fun arguments(frame: Frame, function: MirFunction, call: Int): List<KnownObject?> = List(function.third[call]) { of(frame, function.extra[function.second[call] + it]) }

    private fun returned(frame: Frame): KnownObject? {
        if (frame in returned) return returned[frame]
        returned[frame] = null
        val function = functions[frame.function]
        var result: KnownObject? = null
        for (instruction in 0..<function.heads.size) {
            if (function.op(instruction) != MirOp.RET) continue
            val value = of(frame, function.first[instruction]) ?: return null
            result = result?.let { common(it, value) ?: return null } ?: value
        }
        returned[frame] = result
        return result
    }

    private fun created(frame: Frame, function: MirFunction, allocation: Int): KnownObject? {
        val argument = function.extra[function.second[allocation]]
        if (function.op(argument) != MirOp.GLOBAL_ADDRESS) return null
        val type = function.first[argument]
        val shape = program.fields.shape(type) ?: return KnownObject(type, emptyMap())
        val content = HashMap<Int, KnownObject?>()
        for (slot in shape.all) {
            if (!slot.representation.isReference || constructions.stability(slot.number) != Constructions.CONSTRUCTED) continue
            for (store in stores.of(slot.number)) if (store.function == frame.function && store.holder == allocation) write(content, slot.number, of(frame, store.value))
        }
        for (instruction in allocation + 1..<function.heads.size) {
            val op = function.op(instruction)
            if (op != MirOp.CALL && op != MirOp.INVOKE || function.third[instruction] < 2) continue
            if (function.extra[function.second[instruction]] == allocation) construct(frame, function, instruction, content)
        }
        return KnownObject(type, content.entries.mapNotNull { (field, value) -> value?.let { field to it } }.toMap())
    }

    private fun write(content: HashMap<Int, KnownObject?>, field: Int, value: KnownObject?) {
        content[field] = if (field in content) null else value
    }

    private fun construct(frame: Frame, function: MirFunction, call: Int, content: HashMap<Int, KnownObject?>) {
        val callee = function.first[call]
        if (functions[callee].isDeclaration || callee in targets || functions[callee].returnType != MirType.VOID) return
        val own = constructing.getOrPut(callee) { written(callee) }
        val inner = functions[callee]
        val forwarded = (0..<inner.heads.size).filter { inner.op(it) == MirOp.CALL && inner.third[it] > 1 && inner.extra[inner.second[it]] == RECEIVER }
        if (own.isEmpty() && forwarded.isEmpty()) return
        val next = Frame(callee, arguments(frame, function, call).mapIndexed { index, value -> value.takeIf { index > 0 } })
        for (store in own) write(content, store.field, of(next, store.value))
        for (instruction in forwarded) guarded(next, instruction) {
            construct(next, inner, instruction, content)
            null
        }
    }

    private fun written(function: Int): List<ConstructorStore> {
        val body = functions[function]
        return (0..<body.heads.size).filter { store ->
            val address = body.first[store]
            body.op(store) == MirOp.STORE && body.op(address) == MirOp.OFFSET && body.first[address] == RECEIVER &&
                body.op(RECEIVER) == MirOp.PARAM && constructions.stability(body.third[address]) == Constructions.CONSTRUCTED
        }.map { ConstructorStore(body.third[body.first[it]], body.second[it]) }
    }

    private companion object {
        const val DEEPEST = 24
        const val DEEPEST_GLOBAL = 2
        const val RECEIVER = 0
        const val NONE = -1
    }
}
