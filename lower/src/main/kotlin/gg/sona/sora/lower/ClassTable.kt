package gg.sona.sora.lower

import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class ClassTable(private val program: ProgramLowering) {
    private val classes = LinkedHashMap<Any, ClassInfo>()
    private val descriptors = LinkedHashMap<Declaration, Int>()
    private val symbols = HashMap<Declaration, String>()
    private val references = HashMap<Declaration, Int>()
    val names = NameTable(program)

    val string: ClassInfo by lazy {
        of(program.resolver.classNamed("kotlin", "String")).also { it.symbol = STRING_SYMBOL }
    }

    val unitObject: Int by lazy {
        val type = of(program.resolver.classNamed("kotlin", "Unit"))
        staticObject("kotlin/Unit", type, ByteArray(BOX_SIZE))
    }

    val classReference: Declaration by lazy { program.resolver.classNamed("kotlin.native.internal", "KClassImpl") }

    val instantiated: Collection<ClassInfo> get() = classes.values

    val described: Set<Declaration> get() = descriptors.keys + classes.keys.filterIsInstance<Declaration>()

    var highestId = 0
        private set

    var needsNames = false
    var needsInstances = false
    private var instances: InstanceTable? = null

    fun of(type: Declaration): ClassInfo = classes[type] ?: when (type.name) {
        STRING -> create(type, ObjectLayout(STRING, STRING_HEADER_SIZE, elementSize = 1))
        WEAK_REFERENCE -> create(type, program.shapes.of(type).also(program.fields::hide).layout.weak())
        in FOREIGN -> create(type, program.shapes.of(type).also(program.fields::hide).layout.foreign())
        BlobLowering.CLASS -> create(type, ObjectLayout(type.name, ArrayType.ByteArray.dataOffset, elementSize = 1))
        ForeignTypes.VECTOR -> create(type, ObjectLayout(type.name, ObjectLayout.HEADER_SIZE + ValueKind.VECTOR.size))
        in PRIMITIVES -> create(type, ObjectLayout(type.name, BOX_SIZE))
        else -> ArrayType.of(type.name)?.let { create(type, it.layout) } ?: plain(type)
    }

    fun array(type: ArrayType): ClassInfo = of(program.resolver.classNamed(type.className.substringBefore('/'), type.name))

    fun flat(type: FlatType, declaration: Declaration): ClassInfo {
        val typeInfo = program.module.add(type.layout.typeInfo())
        val superclass = program.resolver.superclass(declaration)
        return ClassInfo(declaration.name, listOf(declaration), superclass, type.layout, typeInfo) { names.ofType(declaration) }.also { add(type, it) }
    }

    fun box(representation: Representation): ClassInfo =
        of(representation.valueClass ?: program.resolver.classNamed("kotlin", checkNotNull(representation.kind.className)))

    fun closure(
        name: String,
        function: Declaration,
        types: List<Declaration>,
        closure: Closure,
        layout: ObjectLayout = closure.shape.layout,
        nameOf: () -> TypeName = { names.ofReference(function) },
    ): ClassInfo {
        val typeInfo = describe(closure.shape, layout)
        return ClassInfo(name, types, null, layout, typeInfo, closure, function, nameOf).also { add(closure, it) }
    }

    fun frame(name: String, base: Declaration, closure: Closure): ClassInfo {
        val typeInfo = describe(closure.shape)
        return ClassInfo(name, listOf(base), base, closure.shape.layout, typeInfo, closure) { names.ofType(base) }.also { add(closure, it) }
    }

    fun export(type: Declaration, symbol: String) {
        symbols[type] = symbol
        descriptor(type)
    }

    fun describe(shape: ClassShape, layout: ObjectLayout = shape.layout): Int = program.module.add(layout.typeInfo()).also { program.fields.register(it, shape) }

    fun find(type: Declaration): ClassInfo? = classes[type]

    fun descriptor(type: Declaration): Int = classes[type]?.typeInfo ?: descriptors.getOrPut(type) {
        needsNames = true
        program.module.add(ObjectLayout(type.name, ObjectLayout.HEADER_SIZE).typeInfo())
    }

    fun reference(type: Declaration): Int = references.getOrPut(type) {
        needsNames = true
        val shape = program.shapes.of(classReference)
        val bytes = ByteBuffer.allocate(shape.layout.instanceSize).order(ByteOrder.LITTLE_ENDIAN)
        val relocations = listOf(
            Relocation(0, of(classReference).typeInfo, RelocationKind.GLOBAL_32),
            Relocation(shape.own.single().offset, descriptor(type), RelocationKind.GLOBAL_64),
        )
        program.module.add(staticObject("class:${type.name}", bytes.array(), relocations))
    }

    fun string(text: String): Int {
        val isWide = text.any { it.code > LATIN_LIMIT }
        val byteCount = if (isWide) text.length * Char.SIZE_BYTES else text.length
        val size = STRING_HEADER_SIZE + byteCount + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT
        val bytes = ByteBuffer.allocate(size).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putLong(0).putInt(byteCount).putInt(if (isWide) 1 else 0)
        for (character in text) if (isWide) bytes.putChar(character) else bytes.put(character.code.toByte())
        return staticObject("string", string, bytes.array())
    }

    fun emptyArray(type: ArrayType): Int = staticObject("empty:${type.name}", array(type), ByteArray(EMPTY_ARRAY_SIZE))

    fun blob(type: Declaration, elements: ByteArray): Int {
        val dataOffset = ArrayType.ByteArray.dataOffset
        val bytes = ByteBuffer.allocate(dataOffset + elements.size + ObjectLayout.ALIGNMENT - 1 and -ObjectLayout.ALIGNMENT).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(ArrayType.LENGTH_OFFSET, elements.size).put(dataOffset, elements)
        return staticObject("blob", of(type), bytes.array())
    }

    fun number(required: Set<ClassInfo>) {
        val children = HashMap<Any?, LinkedHashSet<Any>>()
        for ((key, type) in classes) {
            var current: Any? = key
            var parent = type.superclass
            while (current != null) {
                children.getOrPut(parent, ::LinkedHashSet).add(current)
                current = parent
                parent = parent?.let(program.resolver::superclass)
            }
        }
        fun visit(types: Collection<Any>?) {
            for (type in types.orEmpty().sortedWith(numberOrder)) {
                classes[type]?.takeIf { needsInstances || it in required }?.id = ++highestId
                visit(children[type])
            }
        }
        visit(children[null])
    }

    fun complete() {
        instances = if (needsInstances) InstanceTable(program.resolver, classes.values) else null
        for ((type, symbol) in symbols) classes[type]?.symbol = symbol
        for (type in classes.values) describe(type, instances?.of(type))
        for ((type, index) in descriptors) if (type !in classes) describe(type, index, instances?.of(type))
    }

    fun replaceLayout(type: ClassInfo, layout: ObjectLayout) {
        type.layout = layout
        describe(type, instances?.of(type))
    }

    private val numberOrder = compareBy<Any>(
        { program.resolver.priority(sourceOf(it).library) },
        { (it as? Declaration)?.uniqueName ?: classes.getValue(it).layout.name },
        { sourceOf(it).unit },
    )

    private fun sourceOf(type: Any): SourceFile {
        val declaration = type as? Declaration ?: classes.getValue(type).let { it.function ?: it.supertypes.first() }
        return declaration.source
    }

    private fun describe(type: ClassInfo, instances: List<IntRange>?) {
        val name = if (needsNames) type.typeName else null
        val typeInfo = type.layout.typeInfo(type.id, type.methods, type.symbol, name?.let(::nameObject), name?.flags ?: 0, instances, type.neverSuspends)
        program.module.replace(type.typeInfo, typeInfo)
    }

    private fun describe(type: Declaration, index: Int, instances: List<IntRange>?) {
        val name = if (needsNames) names.ofType(type) else null
        val layout = ObjectLayout(type.name, ObjectLayout.HEADER_SIZE)
        program.module.replace(index, layout.typeInfo(symbol = symbols[type], nameObject = name?.let(::nameObject), packageLength = name?.flags ?: 0, instances = instances))
    }

    private fun nameObject(name: TypeName): Int = program.string(name.text)

    private fun staticObject(name: String, type: ClassInfo, bytes: ByteArray): Int =
        program.module.add(staticObject(name, bytes, listOf(Relocation(0, type.typeInfo, RelocationKind.GLOBAL_32))))

    private fun staticObject(name: String, bytes: ByteArray, relocations: List<Relocation>) =
        MirGlobal(name, bytes, ObjectLayout.ALIGNMENT, isConstant = true, isExported = false, relocations, isObject = true)

    private fun plain(type: Declaration): ClassInfo {
        val shape = program.shapes.of(type)
        if (program.objective.isObjective(type)) return objective(type, shape)
        if (type.name == PINNED || program.types.isUnboxed(type)) program.fields.hide(shape)
        return create(type, shape.layout).also {
            program.fields.register(it.typeInfo, shape)
            if (type.isContainer) program.fields.distinguish(it.typeInfo)
        }
    }

    private fun objective(type: Declaration, shape: ClassShape): ClassInfo {
        val isMeta = program.resolver.ancestors(type).any { program.objective.isExternal(it) && program.objective.isMeta(it) }
        if (isMeta || !program.objective.isSubclass(type)) throw UnsupportedFeatureException("Objective-C class ${type.name}")
        program.fields.hide(shape)
        return create(type, shape.layout.foreign(isSubclass = true)).also { program.fields.register(it.typeInfo, shape) }
    }

    private fun create(declaration: Declaration, layout: ObjectLayout): ClassInfo {
        val typeInfo = descriptors[declaration] ?: program.module.add(layout.typeInfo())
        val superclass = program.resolver.superclass(declaration)
        val type = ClassInfo(declaration.name, listOf(declaration), superclass, layout, typeInfo) { names.ofType(declaration) }
        return type.also { add(declaration, it) }
    }

    private fun add(key: Any, type: ClassInfo) {
        classes[key] = type
        program.dispatch.add(type)
    }

    private companion object {
        const val STRING = "kotlin/String"
        const val WEAK_REFERENCE = "kotlin.native.ref/RegularWeakReferenceImpl"
        const val PINNED = "kotlinx.cinterop/Pinned"
        const val STRING_SYMBOL = "sora_string_type"
        const val BOX_SIZE = 16
        const val EMPTY_ARRAY_SIZE = 16
        const val STRING_HEADER_SIZE = 16
        const val LATIN_LIMIT = 0xFF
        val FOREIGN = listOf("NSArrayAsKList", "NSMutableArrayAsKMutableList", "NSSetAsKSet", "NSDictionaryAsKMap", "NSEnumeratorAsKIterator")
            .map { "kotlin.native.internal/$it" }.toSet() + setOf("kotlinx.cinterop/ForeignObjCObject", "kotlinx.cinterop/ObjCWeakReferenceImpl")
        val PRIMITIVES = ValueKind.entries.mapNotNull { it.className }.mapTo(HashSet()) { "kotlin/$it" }
    }
}
