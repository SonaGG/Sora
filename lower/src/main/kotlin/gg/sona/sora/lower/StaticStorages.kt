package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot

internal class StaticStorages(private val program: ProgramLowering) {
    private val files = HashMap<SourceFile, StaticStorage>()
    private val classes = HashMap<Declaration, StaticStorage>()
    private val objects = HashMap<Declaration, StaticStorage>()
    private val locals = HashMap<SourceFile, StaticStorage>()
    private val purity = Purity(program)
    private val enums = HashMap<Declaration, EnumStorage>()

    fun of(source: SourceFile): StaticStorage = files[source] ?: run {
        val name = "statics:${source.packageName}:${source.file.index}"
        create(name, source.scope, source.staticFields.filterNot(::isThreadLocal), null, source.staticFields.any(::isThreadLocal)).also { files[source] = it }
    }

    fun of(type: Declaration): StaticStorage = classes[type] ?: run {
        val properties = type.members.filter { it.kind == NodeKind.PROPERTY }.flatMap { it.members }
        val fields = properties.filter { it.kind == NodeKind.FIELD && it.field.isStatic }
        create("statics:${type.name}", type.scope, fields, type).also { classes[type] = it }
    }

    fun holding(field: Declaration): StaticStorage = when {
        field.owner != null -> of(checkNotNull(field.owner))
        isThreadLocal(field) -> ofThread(field.source)
        else -> of(field.source)
    }

    private fun ofThread(source: SourceFile): StaticStorage = locals.getOrPut(source) {
        program.threadStorages.ofFields("${source.packageName}:${source.file.index}", source.scope, source.staticFields.filter(::isThreadLocal))
    }

    private fun isThreadLocal(field: Declaration): Boolean = ThreadStorages.holds(field) || field.parent?.let(ThreadStorages::holds) == true

    private fun create(name: String, scope: Scope, declared: List<Declaration>, owner: Declaration?, isRevocable: Boolean = false): StaticStorage {
        val fields = declared.filterNot { it.field.isFinal && it.constant?.isImmediate(program.types.ofField(it)) == true }
        val shape = ClassShape(name, null, fields.map { it to program.types.ofField(it) })
        val global = if (fields.isEmpty()) NO_GLOBAL else program.statics.instance(name, program.module.add(shape.layout.typeInfo()), shape)
        val pending = shape.own.filter { needsCode(it) }.mapNotNull { it.declaration }.filterNot(::isEager).toSet()
        val initializer = if (pending.isEmpty()) null else program.initializer(name, scope, isRevocable) { flag ->
            initializers.fields(flag, owner, fields.filter { it in pending })
        }
        return StaticStorage(global, shape, initializer, isDeferred = owner == null && pending.all(purity::ofInitializer))
    }

    fun eagerInitializer(source: SourceFile): Int {
        val name = "initialize:eager:${source.packageName}:${source.file.index}"
        val fields = of(source).shape.own.filter { needsCode(it) }.mapNotNull { it.declaration }.filter(::isEager)
        return program.lowered(name, Signature(emptyList(), Representation.UNIT), source.scope) {
            initializers.eagerFields(source.staticFields.filter { it in fields })
        }
    }

    fun ofObject(type: Declaration): StaticStorage = objects[type] ?: if (ThreadStorages.holds(type)) ofThread(type) else ofProgram(type)

    private fun ofThread(type: Declaration): StaticStorage = program.threadStorages.ofObject(type).also { objects[type] = it }

    private fun ofProgram(type: Declaration): StaticStorage {
        val shape = program.shapes.of(type)
        val isConstant = isConstant(type, shape)
        val global = program.statics.instance("object:${type.name}", program.classes.of(type).typeInfo, shape, storesConstants = isConstant)
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR }
        val initializer = if (isConstant) null else program.initializer(type.name, type.scope) { flag ->
            initializers.instance(flag, global, constructor)
        }
        return StaticStorage(global, shape, initializer).also { objects[type] = it }
    }

    fun ofEnum(type: Declaration): EnumStorage = enums[type] ?: run {
        val entries = type.members.filter { it.kind == NodeKind.ENUM_ENTRY }
        val instances = LinkedHashMap<Declaration, Int>()
        val isConstant = entries.all { isConstantEntry(type, it) }
        entries.forEachIndexed { ordinal, entry ->
            val name = entry.simpleName
            val instanceType = entry.members.firstOrNull() ?: type
            val shape = program.shapes.of(instanceType)
            val values = mapOf(
                enumSlot(shape, "kotlin/Enum.name") to StaticValue(program.string(name).toLong()),
                enumSlot(shape, "kotlin/Enum.ordinal") to StaticValue(ordinal.toLong()),
            )
            instances[entry] = program.statics.instance("enum:${type.name}.$name", program.classes.of(instanceType).typeInfo, shape, values, isConstant)
        }
        val initializer = if (isConstant) null else program.initializer(type.name, type.scope) { flag -> initializers.enumEntries(flag, type, instances) }
        val values = program.statics.array("values:${type.name}", instances.values.toList())
        EnumStorage(instances, values, initializer) { entryList(type, it) }.also { enums[type] = it }
    }

    fun nameOffset(type: Declaration): Int = enumSlot(program.shapes.of(type), "kotlin/Enum.name").offset

    fun initializerOfCompanion(type: Declaration): LazyInitializer? {
        val companion = type.companion ?: return null
        return if (isConstant(companion, program.shapes.of(companion))) null else ofObject(companion).initializer
    }

    private fun entryList(type: Declaration, values: Int): Int {
        val source = program.resolver.classNamed("kotlin.enums", "EnumEntries").source
        val list = (0..<source.file.declarationCount).map(source::declaration)
            .first { it.kind == NodeKind.CLASS && it.simpleName == "EnumEntriesList" }
        val shape = program.shapes.of(list)
        val slot = shape.all.single { it.representation.isReference }
        val value = StaticValue(values.toLong())
        return program.statics.instance("entries:${type.name}", program.classes.of(list).typeInfo, shape, mapOf(slot to value))
    }

    private fun enumSlot(shape: ClassShape, property: String): FieldSlot = shape.all.first { it.declaration?.parent?.name == property }

    private fun isConstantEntry(type: Declaration, entry: Declaration): Boolean {
        if (type.companion != null || of(type).initializer != null) return false
        val instanceType = entry.members.firstOrNull() ?: type
        val hasInitializers = listOf(type, instanceType).any { owner ->
            owner.members.any { it.kind == NodeKind.ANONYMOUS_INITIALIZER } || program.shapes.of(owner).own.any(::needsCode)
        }
        val takesArguments = type.members.any { it.kind == NodeKind.CONSTRUCTOR && it.parameters.isNotEmpty() }
        return !hasInitializers && !takesArguments
    }

    private fun isConstant(type: Declaration, shape: ClassShape): Boolean =
        program.resolver.superclass(type) == null && type.members.none { it.kind == NodeKind.ANONYMOUS_INITIALIZER } && shape.own.none(::needsCode)

    private fun isEager(field: Declaration): Boolean = field.owner == null && field.parent?.let(EntryPoint::isEager) == true

    private fun needsCode(slot: FieldSlot): Boolean {
        val field = checkNotNull(slot.declaration)
        return field[Slot.INITIALIZER] != IrTree.NONE && field.constant?.isStorable(slot.representation) != true
    }

    private companion object {
        const val NO_GLOBAL = -1
    }
}
