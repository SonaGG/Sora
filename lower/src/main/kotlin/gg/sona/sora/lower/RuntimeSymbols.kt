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
    val castMessage by lazy { module.add(MirFunction("sora_cast_message", MirType.REF, listOf(MirType.REF, MirType.REF), 0)) }
    val describe by lazy { module.add(MirFunction("sora_describe", MirType.REF, listOf(MirType.REF, MirType.REF), 0)) }
    val findEntry by lazy { module.add(MirFunction("sora_find_enum_entry", MirType.REF, listOf(MirType.REF, MirType.REF, MirType.I32), 0)) }
    val copyArray by lazy { module.add(MirFunction("sora_copy_array", MirType.REF, listOf(MirType.REF), 0)) }
    val copyElements by lazy {
        module.add(
            MirFunction("sora_copy_elements", MirType.VOID, listOf(MirType.REF, MirType.REF, MirType.I32), FunctionFlag.NO_SAFEPOINT.mask),
        )
    }
    private val throwing = lazy { module.add(MirFunction("sora_throw", MirType.VOID, listOf(MirType.REF), FAILURE)) }
    val throwException by throwing
    val reportUncaught by lazy { module.add(MirFunction("sora_report_uncaught", MirType.VOID, listOf(MirType.REF), FAILURE)) }

    val throwsExceptions: Boolean get() = throwing.isInitialized()

    private companion object {
        val FAILURE = FunctionFlag.COLD.mask or FunctionFlag.NO_RETURN.mask or FunctionFlag.NO_SAFEPOINT.mask
    }
}
