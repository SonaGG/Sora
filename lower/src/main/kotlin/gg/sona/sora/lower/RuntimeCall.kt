package gg.sona.sora.lower

internal enum class RuntimeCall(val symbol: String, val packageName: String, val description: String, val catches: Boolean) {
    RUN_JOB(
        "sora_run_job", CONCURRENT,
        "WorkerExecuteLaunchpad(kotlinx.cinterop.CPointer<kotlinx.cinterop.CFunction<*>>;kotlin.native.internal.NativePtr){}", catches = true,
    ),
    RUN_OPERATION("sora_run_operation", CONCURRENT, "WorkerExecuteAfterLaunchpad(kotlin.native.internal.NativePtr){}", catches = true),
    RUN_CLEANER("sora_run_cleaner", INTERNAL, "executeAndRelease(kotlin.native.internal.NativePtr){}", catches = true),
    RUN_UNHANDLED_HOOK("sora_run_unhandled_hook", INTERNAL, "runUnhandledExceptionHook(kotlin.Throwable){}", catches = true),
    REPORT_UNHANDLED("sora_report_unhandled", INTERNAL, "ReportUnhandledException(kotlin.Throwable){}", catches = true),
    THROW_WORKER_TERMINATED("sora_throw_worker_terminated", CONCURRENT, "ThrowWorkerAlreadyTerminated(){}", catches = false),
    THROW_WRONG_WORKER("sora_throw_wrong_worker", CONCURRENT, "ThrowWrongWorkerOrAlreadyTerminated(){}", catches = false),
    THROW_INVALID_FUTURE("sora_throw_invalid_future", CONCURRENT, "ThrowFutureInvalidState(){}", catches = false),
    ;

    companion object {
        private val symbols = entries.associateBy { it.symbol }

        fun of(symbol: String): RuntimeCall? = symbols[symbol]
    }
}

private const val CONCURRENT = "kotlin.native.concurrent"
private const val INTERNAL = "kotlin.native.internal"
