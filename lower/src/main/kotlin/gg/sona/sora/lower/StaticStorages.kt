package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class StaticStorages(private val program: ProgramLowering) {
    private val files = HashMap<SourceFile, StaticStorage>()
    private val objects = HashMap<Declaration, StaticStorage>()

    fun of(source: SourceFile): StaticStorage = files[source] ?: run {
        val fields = source.staticFields.filterNot { it.field.isFinal && it.constant?.isImmediate(program.types.ofField(it)) == true }
        val name = "statics:${source.packageName}"
        val shape = ClassShape(name, null, fields.map { it to program.types.ofField(it) })
        val global = if (fields.isEmpty()) NO_GLOBAL else program.statics.instance(name, program.module.add(shape.layout.typeInfo()), shape)
        val pending = shape.own.filter { needsCode(it) }.mapNotNull { it.declaration }.toSet()
        val initializer = if (pending.isEmpty()) null else program.initializer(name, source) { flag ->
            initializeFile(flag, fields.filter { it in pending })
        }
        StaticStorage(global, shape, initializer).also { files[source] = it }
    }

    fun ofObject(type: Declaration): StaticStorage = objects[type] ?: run {
        val shape = program.shapes.of(type)
        val global = program.statics.instance("object:${type.name}", program.classes.of(type).typeInfo, shape)
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR }
        val initializer = if (isConstant(type, shape)) null else program.initializer(type.name, type.source) { flag ->
            initializeObject(flag, global, constructor)
        }
        StaticStorage(global, shape, initializer).also { objects[type] = it }
    }

    fun initializerOfCompanion(type: Declaration): LazyInitializer? {
        val companion = type.members.firstOrNull { it.kind == NodeKind.CLASS && it.classFlags.kind == ClassKind.COMPANION_OBJECT } ?: return null
        return if (isConstant(companion, program.shapes.of(companion))) null else ofObject(companion).initializer
    }

    private fun isConstant(type: Declaration, shape: ClassShape): Boolean =
        program.resolver.superclass(type) == null && type.members.none { it.kind == NodeKind.ANONYMOUS_INITIALIZER } && shape.own.none(::needsCode)

    private fun needsCode(slot: FieldSlot): Boolean {
        val field = checkNotNull(slot.declaration)
        return field[Slot.INITIALIZER] != IrTree.NONE && field.constant?.isStorable(slot.representation) != true
    }

    private companion object {
        const val NO_GLOBAL = -1
    }
}
