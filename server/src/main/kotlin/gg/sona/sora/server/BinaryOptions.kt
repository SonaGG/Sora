package gg.sona.sora.server

object BinaryOptions {
    private val SWITCHES = setOf(
        "checkStateAtExternalCalls", "compileBitcodeWithXcodeLlvm", "concurrentWeakSweep", "disableMmap", "enableDebugTransparentStepping",
        "enableReleaseBinaryCache", "enableSafepointSignposts", "escapeAnalysisPropagateExiledToHeapObjects", "gcMarkSingleThreaded",
        "gcMutatorsCooperate", "genericSafeCasts", "globalDataLazyInit", "latin1Strings", "macabi", "minidumpOnSIGTERM", "objcDisposeOnMain",
        "objcDisposeWithRunLoop", "objcExportBlockExplicitParameterNames", "objcExportDisableSwiftMemberNameMangling",
        "objcExportErrorOnNameCollisions", "objcExportExpandEntryPoints", "objcExportExplicitMethodFamily",
        "objcExportIgnoreInterfaceMethodCollisions", "objcExportReportNameCollisions", "packFields", "pagedAllocator", "perFileCacheForStdlib",
        "runLLVMPassesInCompiler", "smallBinary", "stripDebugInfoFromNativeLibs", "swiftExport",
    )
    private val NUMBERS = setOf("auxGCThreads", "concurrentMarkMaxIterations", "fixedBlockPageSize", "mmapTag", "preCodegenInlineThreshold")
    private val TEXTS = setOf(
        "bundleId", "bundleShortVersionString", "bundleVersion", "debugCompilationDir", "dumpObjcSelectorToSignatureMapping",
        "forceNativeThreadStateForFunctions", "minidumpLocation", "objcExportEntryPointsPath",
    )
    private val CHOICES = mapOf(
        "androidProgramType" to "standalone nativeActivity",
        "appStateTracking" to "disabled enabled",
        "cCallMode" to "indirect indirectOrDirect directOrIndirect direct",
        "cInterfaceMode" to "none v1",
        "coreSymbolicationImageListType" to "all_loaded only_kotlin",
        "freezing" to "full explicitOnly disabled",
        "gc" to "noop stop_the_world_mark_and_sweep stwms parallel_mark_concurrent_sweep pmcs concurrent_mark_and_sweep cms",
        "gcSchedulerType" to "manual adaptive aggressive",
        "linkRuntime" to "raw optimize",
        "memoryModel" to "strict relaxed experimental",
        "objcExportSuspendFunctionLaunchThreadRestriction" to "main none",
        "runtimeAssertionsMode" to "ignore log panic",
        "sanitizer" to "address thread",
        "sourceInfoType" to "coresymbolication libbacktrace noop",
        "stackProtector" to "no yes strong all",
        "unitSuspendFunctionObjCExport" to "legacy proper",
    ).mapValues { it.value.split(' ') }

    fun problem(name: String, value: String): String? {
        val isValid = when (name) {
            in SWITCHES -> value.toBooleanStrictOrNull() != null
            in NUMBERS -> value.toUIntOrNull() != null
            in TEXTS -> true
            else -> CHOICES[name]?.any { it.equals(value, ignoreCase = true) } ?: return "unknown binary option '$name'"
        }
        return if (isValid) null else "unknown value '$value' of binary option '$name'"
    }
}
