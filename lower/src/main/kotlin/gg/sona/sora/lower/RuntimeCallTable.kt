package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag

internal class RuntimeCallTable(private val program: ProgramLowering) {
    private val exported = HashSet<String>()

    fun export(symbol: String): Boolean {
        if (symbol in exported) return true
        if (symbol == DESCRIBE) return true.also { export(symbol, program.known.describeThrowable, catches = false) }
        val call = RuntimeCall.of(symbol) ?: return false
        export(symbol, program.resolver.topLevelFunction(call.packageName, call.description), call.catches)
        return true
    }

    fun export(symbol: String, target: Declaration, catches: Boolean) {
        if (!exported.add(symbol)) return
        val signature = program.signature(target)
        val visible = if (catches) caught(signature) else signature
        program.lowered(symbol, visible, target.scope, FLAGS) { thunks.runtimeCall(target, signature, catches) }
    }

    fun exportMembers(type: Declaration) {
        for (function in type.functions) {
            val symbol = Annotations.argument(function, EXPORT_ANNOTATION) ?: continue
            if (symbol !in exported) export(symbol, function, catches = false)
        }
    }

    private fun caught(signature: Signature): Signature {
        val results = if (signature.result.isValue) listOf(Representation.POINTER) else emptyList()
        return Signature(signature.parameters + results, Representation.REFERENCE)
    }

    private companion object {
        const val EXPORT_ANNOTATION = "kotlin.native.internal/ExportForCppRuntime"
        const val DESCRIBE = "sora_describe_exception"
        val FLAGS = FunctionFlag.MANAGED.mask or FunctionFlag.EXPORTED.mask or FunctionFlag.NO_INLINE.mask
    }
}
