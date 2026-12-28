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

    fun lowerGenerated(type: Declaration, kind: SyntheticBodyKind) {
        val storage = storage(type)
        storage.initializer?.let(members::ensure)
        when (kind) {
            SyntheticBodyKind.ENUM_VALUES ->
                function.returnValue(builder.call(program.runtime.copyArray, MirType.REF, builder.objectAddress(storage.values)))
            SyntheticBodyKind.ENUM_ENTRIES -> function.returnValue(builder.objectAddress(storage.entries))
            SyntheticBodyKind.ENUM_VALUEOF -> find(type, storage)
        }
    }

    private fun find(type: Declaration, storage: EnumStorage) {
        val name = builder.parameter(0)
        val offset = builder.const(MirType.I32, program.storages.nameOffset(type).toLong())
        val entry = builder.call(program.runtime.findEntry, MirType.REF, builder.objectAddress(storage.values), name, offset)
        val isMissing = flow.split(builder.compare(IntPredicate.EQ, entry, builder.nullRef()))
        val prefix = builder.objectAddress(program.string("Invalid enum value name: "))
        val message = function.concatenate(prefix, builder.parameter(0))
        flow.fail(program.throwers.withMessage("IllegalArgumentException"), message)
        flow.enterFalse(isMissing)
        function.returnValue(entry)
    }

    private fun storage(type: Declaration): EnumStorage = program.storages.ofEnum(type)
}
