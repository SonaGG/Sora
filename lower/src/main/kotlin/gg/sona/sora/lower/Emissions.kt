package gg.sona.sora.lower

import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.SourceTable

internal class Emissions(private val module: MirModule, private val runtime: RuntimeSymbols) {
    private val signatures = HashMap<Int, Signature>()

    fun declare(name: String, signature: Signature, flags: Int): Int {
        val index = module.add(MirFunction(name, signature.result.type, signature.types, flags, results = signature.results))
        if (signature.parameters.any(Representation::isTuple)) signatures[index] = signature
        return index
    }

    fun begin(function: Int, target: MirFunction = module.functions[function]): Emission {
        target.trace(SourceTable())
        return Emission(target, runtime, signatures[function])
    }
}
