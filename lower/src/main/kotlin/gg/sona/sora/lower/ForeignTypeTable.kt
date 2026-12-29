package gg.sona.sora.lower

import gg.sona.sora.klib.Slot

internal class ForeignTypeTable(private val program: ProgramLowering) {
    fun of(scope: Scope, type: Int): ForeignType {
        val representation = program.types.representation(scope, type)
        if (!representation.isReference) return ForeignType(ForeignKind.VALUE, ForeignValues.checked(representation))
        val declaration = program.types.declaration(scope, type)
        val acceptsNull = program.types.erased(scope, type).acceptsNull
        return when {
            declaration == null -> ForeignType(ForeignKind.OBJECT, Representation.POINTER, acceptsNull = acceptsNull)
            declaration.name == VALUE -> structure(scope, type)
            declaration.name in REFERENCES -> ForeignType(ForeignKind.REFERENCE, Representation.POINTER, declaration)
            isEnumeration(declaration) -> ForeignType(ForeignKind.ENUMERATION, program.types.ofReturn(value(declaration)), declaration)
            declaration.name.startsWith(FUNCTION) -> block(scope, type, declaration, acceptsNull)
            else -> ForeignType(ForeignKind.OBJECT, Representation.POINTER, declaration, acceptsNull = acceptsNull)
        }
    }

    fun of(function: Declaration): ForeignSignature {
        val parameters = function.parameters.map { of(function.scope, function.tree[it, Slot.TYPE]) }
        val signature = ForeignSignature(parameters, of(function.scope, function[Slot.TYPE]))
        if ((parameters + signature.result).any { it.kind == ForeignKind.REFERENCE }) {
            throw UnsupportedFeatureException("Kotlin object in a C function type")
        }
        return signature
    }

    fun ofParameter(function: Declaration, parameter: Int): ForeignType = when {
        Annotations.has(function, parameter, TEXT) -> ForeignType(ForeignKind.TEXT, Representation.POINTER)
        Annotations.has(function, parameter, WIDE_TEXT) -> ForeignType(ForeignKind.WIDE_TEXT, Representation.POINTER)
        Annotations.has(function, parameter, ObjectiveNames.CONSUMED) -> of(function.scope, function.tree[parameter, Slot.TYPE]).owned()
        else -> of(function.scope, function.tree[parameter, Slot.TYPE])
    }

    fun ofResult(function: Declaration): ForeignType {
        val type = of(function.scope, function[Slot.TYPE])
        return if (Annotations.has(function, ObjectiveNames.RETURNS_RETAINED)) type.owned() else type
    }

    private fun block(scope: Scope, type: Int, declaration: Declaration, acceptsNull: Boolean): ForeignType {
        val arity = declaration.name.removePrefix(FUNCTION).toIntOrNull() ?: throw UnsupportedFeatureException("${declaration.name} in a C signature")
        val types = List(arity + 1) { index -> program.types.argument(scope, type, index)?.let { [inner, argument] -> of(inner, argument) } ?: ForeignType.ANY }
        val signature = ForeignSignature(types.dropLast(1), types.last())
        return ForeignType(ForeignKind.BLOCK, Representation.POINTER, declaration, block = signature, acceptsNull = acceptsNull)
    }

    fun value(enumeration: Declaration): Declaration = enumeration.functions.first { it.name == "${enumeration.name}.value.<get-value>" }

    private fun structure(scope: Scope, type: Int): ForeignType {
        val [argumentScope, argument] = checkNotNull(program.types.argument(scope, type, 0)) { "CValue without a type" }
        val declaration = checkNotNull(program.types.declaration(argumentScope, argument)) { "CValue of an unknown type" }
        val layout = ForeignTypes.layout(declaration) ?: throw UnsupportedFeatureException("Layout of ${declaration.name}")
        return ForeignType(ForeignKind.STRUCTURE, Representation.REFERENCE, declaration, layout)
    }

    private fun isEnumeration(declaration: Declaration): Boolean = program.resolver.supertypes(declaration).any { it.name == ENUMERATION }

    private companion object {
        const val FUNCTION = "kotlin/Function"
        const val VALUE = "kotlinx.cinterop/CValue"
        const val ENUMERATION = "kotlinx.cinterop/CEnum"
        const val TEXT = "kotlinx.cinterop.internal/CCall.CString"
        const val WIDE_TEXT = "kotlinx.cinterop.internal/CCall.WCString"
        val REFERENCES = setOf("kotlinx.cinterop/CValuesRef", "kotlinx.cinterop/CValues")
    }
}
