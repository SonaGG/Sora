package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction

internal object RuntimeAllocations {
    private const val FREE = "/runtime-allocation-free.txt"
    private val SAFE = FunctionFlag.NO_SAFEPOINT.mask or FunctionFlag.FOREIGN.mask or FunctionFlag.PURE.mask

    private val free: Set<String> by lazy {
        RuntimeAllocations::class.java.getResource(FREE)?.readText().orEmpty().lines().filterTo(HashSet(), String::isNotBlank)
    }

    fun isPossible(function: MirFunction): Boolean = function.flags and SAFE == 0 && function.name !in free
}
