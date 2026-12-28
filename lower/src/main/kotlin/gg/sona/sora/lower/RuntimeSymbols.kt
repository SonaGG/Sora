package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirType

class RuntimeSymbols(module: MirModule) {
    val allocate = module.add(
        MirFunction("sora_allocate", MirType.REF, listOf(MirType.PTR, MirType.I32), FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask),
    )
    val remember = module.add(
        MirFunction(
            "sora_remember",
            MirType.VOID,
            listOf(MirType.REF),
            FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.NO_SAFEPOINT.mask,
        ),
    )
    val setStress by lazy {
        module.add(MirFunction("sora_set_stress", MirType.VOID, listOf(MirType.I1), FunctionFlag.NO_SAFEPOINT.mask))
    }
    val castFailed by lazy { module.add(MirFunction("sora_cast_failed", MirType.VOID, listOf(MirType.REF, MirType.REF), FAILURE)) }
    val throwException by lazy { module.add(MirFunction("sora_throw", MirType.VOID, listOf(MirType.REF), FAILURE)) }
    val fail by lazy { module.add(MirFunction("sora_fail", MirType.VOID, listOf(MirType.REF, MirType.REF), FAILURE)) }
    val divideByZero = module.add(
        MirFunction(
            "sora_divide_by_zero",
            MirType.VOID,
            emptyList(),
            FAILURE,
        ),
    )

    private companion object {
        val FAILURE = FunctionFlag.COLD.mask or FunctionFlag.NO_RETURN.mask or FunctionFlag.NO_SAFEPOINT.mask
    }
}
