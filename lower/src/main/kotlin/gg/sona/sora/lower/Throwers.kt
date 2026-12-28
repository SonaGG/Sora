package gg.sona.sora.lower

import gg.sona.sora.klib.NodeKind
import gg.sona.sora.klib.Slot
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirBuilder
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirType

internal class Throwers(private val program: ProgramLowering) {
    private val throwers = HashMap<String, Int>()

    fun of(exception: String): Int = throwers.getOrPut(exception) { create("throw:$exception", exception, takesMessage = false, 0) }

    fun withMessage(exception: String): Int =
        throwers.getOrPut("$exception(message)") { create("throw:$exception", exception, takesMessage = true, 0) }

    fun export(symbol: String) {
        require(symbol.startsWith(SYMBOL_PREFIX)) { "Unknown runtime requirement $symbol" }
        val name = symbol.removePrefix(SYMBOL_PREFIX).split('_').joinToString("") { it.replaceFirstChar(Char::uppercase) }
        if (symbol !in throwers) throwers[symbol] = create(symbol, name, takesMessage = false, FunctionFlag.EXPORTED.mask)
    }

    private fun create(name: String, exception: String, takesMessage: Boolean, flags: Int): Int {
        val type = program.resolver.classNamed(if (exception in TEXT_EXCEPTIONS) "kotlin.text" else "kotlin", exception)
        val parameters = if (takesMessage) listOf(MirType.REF) else emptyList()
        val function = MirFunction(name, MirType.VOID, parameters, flags or FLAGS)
        val index = program.module.add(function)
        val builder = MirBuilder(function)
        val heap = HeapEmitter(builder, program.runtime)
        heap.startBlock()
        val info = program.classes.of(type)
        val instance = heap.outOfLine { heap.allocate(info.typeInfo, info.layout) }
        val constructor = type.members.first { it.kind == NodeKind.CONSTRUCTOR && accepts(it, takesMessage) }
        val arguments = if (takesMessage) intArrayOf(instance, builder.parameter(0)) else intArrayOf(instance)
        builder.call(program.function(constructor), MirType.VOID, *arguments)
        builder.call(program.runtime.throwException, MirType.VOID, instance)
        builder.unreachable()
        return index
    }

    private fun accepts(constructor: Declaration, takesMessage: Boolean): Boolean {
        val types = constructor.parameters.map { program.types.className(constructor.scope, constructor.tree[it, Slot.TYPE]) }
        return types == if (takesMessage) listOf("kotlin/String") else emptyList()
    }

    companion object {
        const val SYMBOL_PREFIX = "sora_throw_"
        private val TEXT_EXCEPTIONS = setOf("CharacterCodingException")
        private val FLAGS = listOf(FunctionFlag.MANAGED, FunctionFlag.COLD, FunctionFlag.NO_INLINE, FunctionFlag.NO_RETURN).sumOf { it.mask }
    }
}
