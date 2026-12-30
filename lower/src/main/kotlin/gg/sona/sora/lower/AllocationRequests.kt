package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag

internal object AllocationRequests {
    private const val FORBIDDEN = "gg.sona.sora/NoAllocation"

    fun flags(declaration: Declaration): Int = if (Annotations.has(declaration, FORBIDDEN)) FunctionFlag.ALLOCATION_FREE.mask else 0
}
