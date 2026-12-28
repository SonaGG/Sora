package gg.sona.sora.lower

import gg.sona.sora.klib.SyntheticBodyKind
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirType

internal class EnumLowering(
    private val context: LoweringContext,
    private val function: FunctionLowering,
    private val members: MemberLowering,
) {
    private val program = context.program
    private val builder = context.builder
    private val flow = context.flow

    fun read(node: Int): Int {
        storage(checkNotNull(context.resolve(node).parent)).initializer?.let(members::ensure)
        return address(node)
    }

    fun address(node: Int): Int {
        val entry = context.resolve(node)
        return builder.objectAddress(storage(checkNotNull(entry.parent)).instance(entry))
    }

    fun ofValue(type: Declaration, value: Int): Int {
        val companion = checkNotNull(type.companion) { "${type.name} has no companion object" }
        val lookup = companion.functions.first { it.name == "${companion.name}.byValue" }
        val instance = members.instanceOf(companion)
        return flow.call(program.function(lookup), MirType.REF, instance, value)
    }

    fun lowerGenerated(type: Declaration, kind: SyntheticBodyKind) {
        val name = if (kind == SyntheticBodyKind.ENUM_VALUEOF) builder.parameter(0) else Flow.NONE
        function.returnValue(lower(type, kind, name))
    }

    fun lower(type: Declaration, kind: SyntheticBodyKind, name: Int): Int {
        val storage = storage(type)
        storage.initializer?.let(members::ensure)
        return when (kind) {
            SyntheticBodyKind.ENUM_VALUES -> builder.call(program.runtime.copyArray, MirType.REF, builder.objectAddress(storage.values))
            SyntheticBodyKind.ENUM_ENTRIES -> builder.objectAddress(storage.entries)
            SyntheticBodyKind.ENUM_VALUEOF -> find(type, storage, name)
        }
    }

    private fun find(type: Declaration, storage: EnumStorage, name: Int): Int {
        val offset = builder.const(MirType.I32, program.storages.nameOffset(type).toLong())
        val entry = builder.call(program.runtime.findEntry, MirType.REF, builder.objectAddress(storage.values), name, offset)
        val isMissing = flow.split(builder.compare(IntPredicate.EQ, entry, builder.nullRef()))
        val prefix = builder.objectAddress(program.string("Invalid enum value name: "))
        val message = function.concatenate(prefix, name)
        flow.fail(program.throwers.withMessage("IllegalArgumentException"), message)
        flow.enterFalse(isMissing)
        return entry
    }

    private fun storage(type: Declaration): EnumStorage = program.storages.ofEnum(type)
}
