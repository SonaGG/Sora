package gg.sona.sora.compiler

import gg.sona.sora.codegen.CodegenException
import gg.sona.sora.lower.UnsupportedFeatureException
import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirModule

internal object RuntimeSymbolCheck {
    private val UNDEFINED = Regex("""undefined symbol: (\S+)|"_(\S+)", referenced from:""")

    inline fun guard(module: MirModule, link: () -> Unit) {
        try {
            link()
        } catch (failure: CodegenException) {
            throw missing(module, failure) ?: failure
        }
    }

    fun missing(module: MirModule, failure: CodegenException): UnsupportedFeatureException? {
        val undefined = UNDEFINED.findAll(failure.message.orEmpty()).mapTo(HashSet()) { it.groupValues[1].ifEmpty { it.groupValues[2] } }
        val function = module.functions.firstOrNull { it.isDeclaration && it.flags and FunctionFlag.FOREIGN.mask == 0 && it.name in undefined }
        return function?.let { UnsupportedFeatureException("Runtime function ${it.name}") }
    }
}
