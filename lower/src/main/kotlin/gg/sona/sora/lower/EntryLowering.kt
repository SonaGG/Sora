package gg.sona.sora.lower

import gg.sona.sora.klib.ClassKind
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.MirType

internal class EntryLowering(private val context: LoweringContext, private val function: FunctionLowering, private val members: MemberLowering) {
    private val program = context.program
    private val source = context.source
    private val builder = context.builder
    private val locals = function.locals

    fun constructor(declaration: Declaration, signature: Signature, returnsSelf: Boolean) {
        val owner = checkNotNull(declaration.owner)
        locals.type = owner
        val captures = program.capturesOf(declaration)
        val first = if (returnsSelf) 0 else 1 + captures.size
        parameters(declaration, signature, first)
        if (returnsSelf) {
            program.storages.initializerOfCompanion(owner)?.let(members::ensure)
            return
        }
        locals.enter(owner, context.parameter(0), Representation.REFERENCE)
        if (owner.name == CLEANER) builder.call(program.external(REGISTER_CLEANER, REGISTRATION), MirType.VOID, locals.self)
        captures(captures, first = 1)
        val shape = program.shapes.of(owner)
        captures.forEachIndexed { index, capture -> members.store(locals.self, shape.slot(capture.symbol), context.parameter(index + 1)) }
        if (owner.classFlags.kind != ClassKind.ENUM_CLASS) program.storages.of(owner).initializer?.let(members::ensure)
        if (owner.classFlags.kind != ClassKind.ENUM_CLASS) program.storages.initializerOfCompanion(owner)?.let(members::ensure)
        shape.outer?.let { members.store(locals.self, it, context.parameter(first)) }
    }

    fun function(declaration: Declaration, signature: Signature) {
        val captures = program.capturesOf(declaration)
        captures(captures, first = 0)
        parameters(declaration, signature, captures.size)
        if (declaration[Slot.DISPATCH_RECEIVER] != IrTree.NONE) {
            locals.enter(checkNotNull(declaration.owner), context.parameter(captures.size), signature.parameters[captures.size])
        }
        statics(declaration)
    }

    fun statics(declaration: Declaration) {
        if (declaration.isLocal || declaration.isSynthetic || declaration[Slot.DISPATCH_RECEIVER] != IrTree.NONE) return
        val storage = declaration.owner?.let(program.storages::of) ?: program.storages.of(source)
        if (!storage.isDeferred) storage.initializer?.let(members::ensure)
    }

    fun captures(captures: List<Capture>, first: Int) {
        captures.forEachIndexed { index, capture -> function.bind(capture.symbol, context.parameter(index + first), capture.representation) }
    }

    private fun parameters(declaration: Declaration, signature: Signature, first: Int) {
        declaration.parameters.forEachIndexed { index, parameter ->
            locals.bind(declaration, parameter, context.parameter(index + first), signature.parameters[index + first])
        }
    }

    private companion object {
        const val CLEANER = "kotlin.native.ref/CleanerImpl"
        const val REGISTER_CLEANER = "sora_register_cleaner"
        val REGISTRATION = Signature(listOf(Representation.REFERENCE), Representation.UNIT)
    }
}
