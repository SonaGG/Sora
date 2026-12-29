package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.mir.FunctionFlag

internal class SyntheticMembers(private val program: ProgramLowering) {
    fun member(type: ClassInfo, selector: Selector): Int? {
        val closure = type.closure
        return if (closure == null) ofAnnotation(type, selector) ?: ofForeign(type, selector) else ofReference(type, closure, selector)
    }

    private fun ofAnnotation(type: ClassInfo, selector: Selector): Int? {
        val annotation = type.supertypes.singleOrNull()?.takeIf { !it.isSynthetic && it.classFlags.kind == ClassKind.ANNOTATION_CLASS } ?: return null
        val known = program.known
        val member = overridden(selector, listOf(known.equals, known.hashCode, known.toString)) ?: return null
        return lowered(annotation.name, annotation.scope, selector, member) { annotations.lower(annotation, member) }
    }

    private fun ofForeign(type: ClassInfo, selector: Selector): Int? {
        if (!type.layout.isForeign) return null
        val known = program.known
        val member = overridden(selector, listOf(known.equals, known.hashCode, known.toString)) ?: return null
        val declaration = type.supertypes.single()
        if (program.resolver.implementation(declaration, member)?.owner?.name?.let { it != ANY } == true) return null
        return lowered(declaration.name, declaration.scope, selector, member) { objectives.member(member) }
    }

    private fun ofReference(type: ClassInfo, closure: Closure, selector: Selector): Int? {
        val reflection = closure.reflection ?: return null
        val known = program.known
        overridden(selector, listOf(known.equals, known.hashCode))?.let { member ->
            return lowered(type.name, checkNotNull(type.function).scope, selector, member) { identities.lower(closure, member) }
        }
        val name = reflection.name ?: return null
        val isSuspend = checkNotNull(type.function).isSuspend
        val text = if (name == CONSTRUCTOR) "constructor" else if (isSuspend) "suspend function $name" else "function $name"
        val value = when (overridden(selector, listOf(known.toString, known.callableName, known.callableReturnType))) {
            known.toString -> { -> program.string(text) }
            known.callableName -> { -> program.string(name) }
            known.callableReturnType -> { -> checkNotNull(reflection.returnType).let { program.reflection.of(it.scope, it.type, it.container) } }
            else -> return null
        }
        return lowered(type.name, checkNotNull(type.function).scope, selector, selector.declaration) { identities.lowerConstant(value()) }
    }

    private fun overridden(selector: Selector, members: List<Declaration>): Declaration? =
        members.firstOrNull { program.resolver.overrides(selector.declaration, it) }

    private fun lowered(owner: String, scope: Scope, selector: Selector, member: Declaration, body: FunctionLowering.() -> Unit): Int =
        program.lowered("$owner.${member.simpleName}", selector.signature, scope, FunctionFlag.MANAGED.mask, body = body)

    private companion object {
        const val ANY = "kotlin/Any"
        const val CONSTRUCTOR = "<init>"
    }
}
