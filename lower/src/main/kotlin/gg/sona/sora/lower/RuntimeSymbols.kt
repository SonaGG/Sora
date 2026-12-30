package gg.sona.sora.lower

import gg.sona.sora.mir.FunctionFlag
import gg.sona.sora.mir.MirFunction
import gg.sona.sora.mir.MirModule
import gg.sona.sora.mir.MirType

class RuntimeSymbols(private val module: MirModule, internal val collects: Boolean = true) {
    val allocate = module.add(
        MirFunction("sora_allocate", MirType.REF, listOf(MirType.PTR, MirType.I32), FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask),
    )
    val create = module.add(MirFunction("sora.new", MirType.REF, listOf(MirType.PTR, MirType.I64), 0))
    val remember = module.add(
        MirFunction(
            "sora_remember",
            MirType.VOID,
            listOf(MirType.REF),
            FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.NO_SAFEPOINT.mask,
        ),
    )
    val rememberElement by lazy {
        val flags = FunctionFlag.COLD.mask or FunctionFlag.NO_INLINE.mask or FunctionFlag.NO_SAFEPOINT.mask
        module.add(MirFunction("sora_remember_element", MirType.VOID, listOf(MirType.REF, MirType.REF), flags))
    }
    val reclaim by lazy { leaf("sora_reclaim", MirType.VOID, MirType.REF, MirType.I32) }
    val escaped by lazy { leaf("sora.escaped", MirType.I1, MirType.REF) }
    val hold by lazy { leaf("sora.hold", MirType.VOID, MirType.REF) }
    val setStress by lazy {
        module.add(MirFunction("sora_set_stress", MirType.VOID, listOf(MirType.I1), FunctionFlag.NO_SAFEPOINT.mask))
    }
    val limitVectors by lazy { leaf("sora_limit_vectors", MirType.VOID, MirType.I32) }
    val castMessage by lazy { module.add(MirFunction("sora_cast_message", MirType.REF, listOf(MirType.REF, MirType.REF), 0)) }
    val describe by lazy { module.add(MirFunction("sora_describe", MirType.REF, listOf(MirType.REF, MirType.REF), 0)) }
    val findEntry by lazy { module.add(MirFunction("sora_find_enum_entry", MirType.REF, listOf(MirType.REF, MirType.REF, MirType.I32), 0)) }
    private val copying = lazy { module.add(MirFunction("sora_copy_array", MirType.REF, listOf(MirType.REF), 0)) }
    val copyArray by copying
    val copyElements by lazy {
        module.add(
            MirFunction("sora_copy_elements", MirType.VOID, listOf(MirType.REF, MirType.REF, MirType.I32), FunctionFlag.NO_SAFEPOINT.mask),
        )
    }
    val beginInitialization by lazy {
        module.add(MirFunction("sora_begin_initialization", MirType.I32, listOf(MirType.PTR), FunctionFlag.COLD.mask))
    }
    val endInitialization by lazy { leaf("sora_end_initialization", MirType.VOID, MirType.PTR, MirType.I32) }
    val fillBoxes by lazy { leaf("sora_fill_boxes", MirType.VOID, MirType.REF, MirType.PTR, MirType.I32) }
    val foreignMark by lazy { leaf("sora_foreign_mark", MirType.PTR) }
    val foreignRelease by lazy { leaf("sora_foreign_release", MirType.VOID, MirType.PTR) }
    val foreignAllocate by lazy { leaf("sora_foreign_allocate", MirType.PTR, MirType.I64) }
    val foreignString by lazy { leaf("sora_foreign_string", MirType.PTR, MirType.REF) }
    val foreignWideString by lazy { leaf("sora_foreign_wide_string", MirType.PTR, MirType.REF) }
    private val throwing = lazy { module.add(MirFunction("sora_throw", MirType.VOID, listOf(MirType.REF), FAILURE)) }
    val throwException by throwing
    val reportUncaught by lazy { module.add(MirFunction("sora_report_uncaught", MirType.VOID, listOf(MirType.REF), FAILURE)) }

    private val vectorElements = HashMap<MirType, Int>()

    val copyFunction: Int? get() = if (copying.isInitialized()) copyArray else null

    val throwsExceptions: Boolean get() = throwing.isInitialized()

    fun vectorElement(type: MirType): Int = vectorElements.getOrPut(type) {
        val flags = FunctionFlag.NO_SAFEPOINT.mask or FunctionFlag.PURE.mask
        module.add(MirFunction("sora.element.${type.name}", type, listOf(MirType.V128, MirType.I32), flags))
    }

    private fun leaf(name: String, result: MirType, vararg parameters: MirType): Int =
        module.add(MirFunction(name, result, parameters.toList(), FunctionFlag.NO_SAFEPOINT.mask))

    private companion object {
        val FAILURE = FunctionFlag.COLD.mask or FunctionFlag.NO_RETURN.mask or FunctionFlag.NO_SAFEPOINT.mask
    }
}
