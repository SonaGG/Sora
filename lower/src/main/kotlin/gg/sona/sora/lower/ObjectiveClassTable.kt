package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirGlobal
import gg.sona.sora.mir.Relocation
import gg.sona.sora.mir.RelocationKind
import java.nio.ByteBuffer
import java.nio.ByteOrder

internal class ObjectiveClassTable(private val program: ProgramLowering) {
    private val definitions = HashMap<Declaration, Int>()
    private val getters = HashMap<Declaration, Int>()

    fun getter(type: Declaration): Int = getters.getOrPut(type) {
        val signature = Signature(emptyList(), Representation.POINTER)
        val definition = definition(type)
        program.lowered("objective:class:${type.uniqueName}", signature, type.scope) { objectives.registerClass(type, definition) }
    }

    fun definition(type: Declaration): Int = definitions.getOrPut(type) { define(type, methods(type)) }

    fun protocols(type: Declaration): List<Declaration> =
        program.resolver.supertypes(type).filter { program.objective.isExternal(it) && program.objective.isProtocol(it) }

    private fun define(type: Declaration, methods: List<ObjectiveMethod>): Int {
        val bytes = ByteBuffer.allocate(HEADER_SIZE + methods.size * METHOD_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        bytes.putInt(PROTOCOLS_OFFSET, protocols(type).size).putInt(METHODS_OFFSET, methods.size)
        val relocations = ArrayList<Relocation>()
        fun text(offset: Int, value: String) = relocations.add(Relocation(offset, program.objective.text(value), RelocationKind.GLOBAL_32))
        Annotations.texts(type, ObjectiveNames.EXPORTED_CLASS)?.let { text(NAME_OFFSET, it.firstOrNull()?.ifEmpty { null } ?: type.simpleName) }
        relocations.add(Relocation(TYPE_OFFSET, program.classes.of(type).typeInfo, RelocationKind.GLOBAL_32))
        methods.forEachIndexed { index, method ->
            val offset = HEADER_SIZE + index * METHOD_SIZE
            text(offset, method.selector)
            text(offset + Int.SIZE_BYTES, method.encoding)
            relocations.add(Relocation(offset + 2 * Int.SIZE_BYTES, method.function, RelocationKind.FUNCTION_32))
        }
        val name = "objective:definition:${type.uniqueName}"
        return program.module.add(MirGlobal(name, bytes.array(), Long.SIZE_BYTES, isConstant = false, isExported = false, relocations))
    }

    private fun methods(type: Declaration): List<ObjectiveMethod> {
        val overriding = type.functions.filterNot(Declaration::isAbstract).flatMap { function ->
            messages(function).distinctBy { it.second.selector }.map { [declaration, message] -> overriding(type, function, declaration, message) }
        }
        val actions = type.functions.filter { Annotations.has(it, ObjectiveNames.ACTION) }.map { action(type, it, actionSelector(it)) }
        val outlets = type.members.filter { it.kind == NodeKind.PROPERTY && Annotations.has(it, ObjectiveNames.OUTLET) }.map { property ->
            val setter = property.members.first { it.node == property[Slot.SETTER_FUNCTION] }
            action(type, setter, "set${property.simpleName.replaceFirstChar(Char::uppercase)}:")
        }
        val initializers = type.members.filter { it.kind == NodeKind.CONSTRUCTOR && Annotations.has(it, ObjectiveNames.OVERRIDES_INITIALIZER) }
        return (overriding + actions + outlets + initializers.map { initializer(type, it) }).distinctBy { it.selector }
    }

    private fun messages(function: Declaration): List<Pair<Declaration, ObjectiveMessage>> =
        program.resolver.overridden(function).flatMap { base -> ObjectiveMessage.of(base)?.let { listOf(base to it) } ?: messages(base) }

    private fun overriding(type: Declaration, function: Declaration, declaration: Declaration, message: ObjectiveMessage): ObjectiveMethod {
        if (message.consumesReceiver) throw UnsupportedFeatureException("Override of ${message.selector}")
        val parameters = declaration.parameters.drop(1).map { program.foreignTypes.ofParameter(declaration, it) }
        val types = signature(parameters, program.foreignTypes.ofResult(declaration))
        return ObjectiveMethod(message.selector, message.encoding, implementation(type, message.selector, types, function))
    }

    private fun action(type: Declaration, function: Declaration, selector: String): ObjectiveMethod {
        val parameters = function.parameters.drop(1).map { program.foreignTypes.ofParameter(function, it) }
        val types = signature(parameters, program.foreignTypes.ofResult(function))
        return ObjectiveMethod(selector, ObjectiveEncoding.ofAction(parameters.size), implementation(type, selector, types, function))
    }

    private fun actionSelector(function: Declaration): String = function.simpleName + buildString {
        function.parameters.drop(1).forEachIndexed { index, parameter ->
            if (index > 0) append(function.source.string(function.tree[parameter, Slot.NAME]))
            append(':')
        }
    }

    private fun initializer(type: Declaration, constructor: Declaration): ObjectiveMethod {
        val superclass = program.objective.external(type)
        val base = superclass.members.firstOrNull { it.kind == NodeKind.CONSTRUCTOR && shape(it) == shape(constructor) }
        val selector = base?.let { Annotations.texts(it, ObjectiveNames.CONSTRUCTOR) }?.firstOrNull()
            ?: throw UnsupportedFeatureException("Initializer overridden by ${constructor.name}")
        val message = program.resolver.ancestors(superclass).flatMap { it.functions }.firstNotNullOfOrNull { function ->
            ObjectiveMessage.of(function)?.takeIf { it.selector == selector }
        }
        val parameters = base.parameters.map { program.foreignTypes.ofParameter(base, it) }
        val types = signature(parameters, ForeignType.CONSUMED_RECEIVER)
        val function = program.callbacks.define(nameOf(type, selector), types, constructor.scope) { objectives.initialize(constructor, types, it) }
        return ObjectiveMethod(selector, message?.encoding ?: "@@:${"@".repeat(parameters.size)}", function)
    }

    private fun shape(constructor: Declaration): List<Pair<String, String?>> = constructor.parameters.map {
        constructor.source.string(constructor.tree[it, Slot.NAME]) to program.types.className(constructor.scope, constructor.tree[it, Slot.TYPE])
    }

    private fun signature(parameters: List<ForeignType>, result: ForeignType) =
        ForeignSignature(listOf(ForeignType.RECEIVER, ForeignType.ADDRESS) + parameters, result)

    private fun implementation(type: Declaration, selector: String, types: ForeignSignature, function: Declaration): Int =
        program.callbacks.define(nameOf(type, selector), types, function.scope) { objectives.implement(function, types, it) }

    private fun nameOf(type: Declaration, selector: String): String = "objective:method:${type.uniqueName}:$selector"

    private companion object {
        const val NAME_OFFSET = 8
        const val TYPE_OFFSET = 12
        const val PROTOCOLS_OFFSET = 16
        const val METHODS_OFFSET = 20
        const val HEADER_SIZE = 24
        const val METHOD_SIZE = 16
    }
}
