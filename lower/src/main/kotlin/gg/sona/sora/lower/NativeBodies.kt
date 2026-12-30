package gg.sona.sora.lower

internal object NativeBodies {
    const val DEFAULT_TO_STRING = "sora_object_to_string"
    private const val YOUNG = "gg.sona.sora.runtime/YoungCollections"

    private val libraryBodies = mapOf(
        "$YOUNG.isSupported.<get-isSupported>" to "sora_counts_collections",
        "$YOUNG.count.<get-count>" to "sora_young_count",
        "$YOUNG.totalPauseNanoseconds.<get-totalPauseNanoseconds>" to "sora_young_total_pause",
        "$YOUNG.longestPauseNanoseconds.<get-longestPauseNanoseconds>" to "sora_young_longest_pause",
        "$YOUNG.allocatedBytes.<get-allocatedBytes>" to "sora_allocated_bytes",
        "$YOUNG.survivingBytes.<get-survivingBytes>" to "sora_surviving_bytes",
        "$YOUNG.reserve" to "sora_reserve_young",
    )

    private val bodies = libraryBodies + mapOf(
        "$YOUNG.collect" to "sora_collect_young",
        "kotlin/Any.toString" to DEFAULT_TO_STRING,
        "kotlin/Double.toString" to "sora_double_to_string",
        "kotlin/Float.toString" to "sora_float_to_string",
        "kotlinx.cinterop/Pinned.unpin" to "sora_unpin",
        "kotlin.native.ref/RegularWeakReferenceImpl.get" to "sora_weak_target",
    )

    val leaves: Set<String> = libraryBodies.values.toSet()

    fun of(declaration: Declaration): String? = bodies[declaration.name]
}
