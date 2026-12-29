package gg.sona.sora.link

internal object OptionalSymbols {
    private val arrays = listOf("", "boolean_", "byte_", "char_", "short_", "int_", "long_", "float_", "double_", "native_ptr_").map { "${it}array_type" }

    private val data = arrays + listOf("string_type", "static_objects", "static_references")

    private val calls = listOf(
        "run_job", "run_operation", "run_cleaner", "run_unhandled_hook", "report_unhandled", "describe_exception",
    )

    private val exceptions = listOf(
        "array_index_out_of_bounds_exception", "character_coding_exception", "illegal_argument_exception", "illegal_state_exception",
        "index_out_of_bounds_exception", "out_of_memory_error", "worker_terminated", "wrong_worker", "invalid_future",
    ).map { "throw_$it" }

    private val collectionDetails = listOf(
        "Epoch", "StartTime", "EndTime", "FirstPauseRequestTime", "FirstPauseStartTime", "FirstPauseEndTime", "SecondPauseRequestTime",
        "SecondPauseStartTime", "SecondPauseEndTime", "PostGcCleanupTime", "MarkStats", "SweepStats", "RootSet", "MemoryUsageBefore", "MemoryUsageAfter",
    ).map { "Kotlin_Internal_GC_GCInfoBuilder_set$it" }

    val names: List<String> = (data + calls + exceptions).map { "sora_$it" } + collectionDetails
}
