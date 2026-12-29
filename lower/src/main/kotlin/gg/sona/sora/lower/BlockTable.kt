package gg.sona.sora.lower

internal class BlockTable(private val program: ProgramLowering) {
    private val invokers = HashMap<List<Any?>, Int>()
    private val functions = HashMap<List<Any?>, ClassInfo>()

    fun invoker(block: ForeignSignature): Int = invokers.getOrPut(block.key) {
        val types = ForeignSignature(listOf(ForeignType.ADDRESS) + block.parameters, block.result)
        program.callbacks.define("block:${invokers.size}", types, method(block).scope) { objectives.invokeFunction(types, method(block), it) }
    }

    fun function(block: ForeignSignature): ClassInfo = functions.getOrPut(block.key) {
        val method = method(block)
        val type = checkNotNull(method.owner)
        val signature = program.signature(method)
        val name = "block:${functions.size}:${type.name}"
        val shape = ClassShape(name, null, emptyList(), program.fields)
        val index = program.lowered(name, signature, method.scope, isShared = true) { objectives.invokeBlock(block) }
        val closure = Closure(listOf(method), index, signature, shape, 0, emptyList(), emptyList())
        program.classes.closure(name, type, listOf(type), closure, shape.layout.foreign())
    }

    private fun method(block: ForeignSignature): Declaration =
        checkNotNull(program.resolver.functionNamed("kotlin/Function${block.parameters.size}.invoke"))
}
