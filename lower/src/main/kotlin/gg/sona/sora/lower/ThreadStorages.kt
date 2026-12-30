package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirGlobal
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class ThreadStorages(private val program: ProgramLowering) {
    private var count = 0

    fun ofFields(name: String, scope: Scope, fields: List<Declaration>): StaticStorage {
        val shape = ClassShape(name, null, fields.map { it to program.types.ofField(it) }, program.fields)
        val typeInfo = program.classes.describe(shape)
        return create(name, scope, null, shape, typeInfo, { program.storages.of(fields.first().source).initializer }) { instance ->
            initializers.fields(instance, shape, fields)
        }
    }

    fun ofObject(type: Declaration): StaticStorage {
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR }
        return create(type.name, type.scope, type, program.shapes.of(type), program.classes.of(type).typeInfo, { null }) { instance ->
            initializers.construct(instance, constructor)
        }
    }

    fun complete() {
        if (count == 0) return
        val bytes = ByteBuffer.allocate(Int.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN).putInt(count).array()
        program.module.add(MirGlobal(COUNT, bytes, Int.SIZE_BYTES, isConstant = true, isExported = true))
    }

    private fun create(name: String, scope: Scope, type: Declaration?, shape: ClassShape, typeInfo: Int, shared: () -> LazyInitializer?, initialize: FunctionLowering.(Int) -> Unit): StaticStorage {
        val index = count
        count += 2
        val signature = Signature(emptyList(), Representation.REFERENCE)
        val creator = program.lowered("create:$name", signature, scope, COLD) {
            threads.create(index, type, typeInfo, shape.layout, shared()) { initialize(it) }
        }
        val accessor = program.lowered("local:$name", signature, scope) { threads.access(index, creator) }
        return StaticStorage(NO_GLOBAL, shape, null, accessor)
    }

    companion object {
        private const val ANNOTATION = "kotlin.native.concurrent/ThreadLocal"
        private const val COUNT = "sora_thread_local_count"
        private const val NO_GLOBAL = -1
        private val COLD = listOf(FunctionFlag.MANAGED, FunctionFlag.COLD, FunctionFlag.NO_INLINE).sumOf { it.mask }

        fun holds(declaration: Declaration): Boolean = Annotations.has(declaration, ANNOTATION)
    }
}
