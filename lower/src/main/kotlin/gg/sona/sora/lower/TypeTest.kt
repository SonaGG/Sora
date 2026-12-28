package gg.sona.sora.lower

import gg.sona.sora.klib.IrDecoder
import gg.sona.sora.klib.IrTree
import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Nullability
import gg.sona.sora.klib.Slot
import gg.sona.sora.klib.SymbolReference
import gg.sona.sora.mir.IntPredicate
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirType

internal class TypeTest(private val program: ProgramLowering, private val source: SourceFile, private val builder: MirBuilder, private val flow: Flow) {
    fun isInstance(value: Int, type: Int): Int {
        val tree = IrTree(64)
        val node = source.file.type(type, IrDecoder(tree))
        if (tree.kind(node) != NodeKind.SIMPLE_TYPE) throw UnsupportedFeatureException("Type test")
        val acceptsNull = tree[node, Slot.NULLABILITY] == Nullability.MARKED_NULLABLE.ordinal
        val expected = exactClass(source.name(SymbolReference(tree[node, Slot.SYMBOL])))
        val result = flow.join(Representation.BOOLEAN)
        val isNull = flow.split(builder.compare(IntPredicate.EQ, value, builder.nullRef()))
        flow.jump(result, builder.const(MirType.I1, if (acceptsNull) 1 else 0))
        flow.enterFalse(isNull)
        val actual = builder.toPointer(builder.load(MirType.I32, value, Int.SIZE_BYTES))
        flow.jump(result, builder.compare(IntPredicate.EQ, actual, builder.globalAddress(expected.typeInfo)))
        return flow.place(result)
    }

    private fun exactClass(name: String): ClassInfo {
        if (name == "kotlin/String") return program.classes.string
        val primitive = Representation.entries.firstOrNull { it.isPrimitive && name == "kotlin/${it.className}" }
        return program.classes.box(primitive ?: throw UnsupportedFeatureException("Type test for $name"))
    }
}
