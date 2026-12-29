package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.MirType

internal class ObjectiveTable(private val program: ProgramLowering) {
    private val references = HashMap<String, Int>()
    private val texts = HashMap<String, Int>()
    private val tests = HashMap<Declaration, Int>()
    private val requirements = ObjectiveRequirements(program)
    val blocks = BlockTable(program)
    val classes = ObjectiveClassTable(program)

    val linkerOptions: List<String> get() = if (requirements.convertsObjects) LINKED else emptyList()

    val keep: Int by lazy { program.module.add(MirFunction("sora.keep", MirType.VOID, listOf(MirType.REF), FunctionFlag.NO_SAFEPOINT.mask)) }

    val pointerFunction: Int by lazy {
        val signature = Signature(listOf(Representation.REFERENCE), Representation.POINTER)
        program.lowered("objective:pointer", signature, program.known.throwable.scope, isShared = true) { objectives.pointer() }
    }

    fun selector(name: String): Int = reference("sora.selector:$name")

    fun reference(type: Declaration): Int {
        program.foreignFunctions.use(type.source.library)
        return reference("sora.class:${nameOf(type)}")
    }

    fun messenger(name: String): Int = reference("sora.messenger:$name")

    fun text(value: String): Int = texts.getOrPut(value) {
        program.module.add(MirGlobal("text:$value", value.encodeToByteArray() + 0, 1, isConstant = true, isExported = false))
    }

    fun isExternal(type: Declaration): Boolean =
        !type.isSynthetic && type.kind == NodeKind.CLASS && Annotations.has(type, ObjectiveNames.EXTERNAL_CLASS)

    fun isObjective(type: Declaration): Boolean = !type.isSynthetic && program.resolver.ancestors(type).any { it.name == ObjectiveNames.OBJECT }

    fun isSubclass(type: Declaration): Boolean = isObjective(type) && !isExternal(type) && !ObjectiveNames.isOpaque(type.name)

    fun isProtocol(type: Declaration): Boolean = type.classFlags.kind == ClassKind.INTERFACE && !isMeta(type)

    fun isMeta(type: Declaration): Boolean = type.name.endsWith(ObjectiveNames.META)

    fun isObjective(type: ForeignType): Boolean = type.isReceiver || type.declaration?.let(::isObjective) == true

    fun isClassObject(type: Declaration): Boolean =
        type.kind == NodeKind.CLASS && type.classFlags.kind == ClassKind.COMPANION_OBJECT && type.owner?.let(::isExternal) == true

    fun protocolGetter(type: Declaration): String? = Annotations.texts(type, ObjectiveNames.EXTERNAL_CLASS)?.firstOrNull()?.ifEmpty { null }

    fun protocolName(type: Declaration): String = type.simpleName.removeSuffix(ObjectiveNames.PROTOCOL)

    fun external(superclass: Declaration): Declaration =
        generateSequence(superclass, program.resolver::superclass).firstOrNull(::isExternal)
            ?: throw UnsupportedFeatureException("Objective-C superclass of ${superclass.name}")

    fun converts(type: ForeignType) {
        requirements.convertObjects()
        val declaration = type.declaration
        val isPlain = type.isReceiver || declaration != null && (declaration.name == STRING || isObjective(declaration))
        if (!isPlain || declaration != null && declaration.simpleName in COLLECTIONS) requirements.convertCollections()
    }

    fun use(external: String, isDeclared: Boolean) {
        requirements.use(external)
        if (isDeclared && external in CONVERSIONS) requirements.convertCollections()
    }

    fun test(type: Declaration): Int? {
        if (!isExternal(type) && !ObjectiveNames.isOpaque(type.name)) return null
        return tests.getOrPut(type) {
            val signature = Signature(listOf(Representation.REFERENCE), Representation.BOOLEAN)
            program.lowered("is:${type.uniqueName}", signature, type.scope, isShared = true) { objectives.isInstance(type) }
        }
    }

    private fun nameOf(type: Declaration): String =
        Annotations.texts(type, ObjectiveNames.EXTERNAL_CLASS)?.getOrNull(1)?.ifEmpty { null } ?: type.simpleName

    private fun reference(name: String): Int = references.getOrPut(name) {
        program.module.add(MirFunction(name, MirType.PTR, emptyList(), FunctionFlag.NO_SAFEPOINT.mask or FunctionFlag.PURE.mask))
    }

    private companion object {
        val LINKED = listOf("-lobjc", "-needed_framework", "Foundation")
        const val STRING = "kotlin/String"
        val CONVERSIONS = setOf("Kotlin_Interop_refFromObjC", "Kotlin_Interop_refToObjC")
        val COLLECTIONS = listOf("NSArray", "NSMutableArray", "NSSet", "NSMutableSet", "NSDictionary", "NSMutableDictionary").toHashSet()
    }
}
