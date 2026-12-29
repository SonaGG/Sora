package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path

internal class MacLinker(codegen: NativeCodegen, runtimeDirectory: Path, target: Target) : ProgramLinker(codegen, runtimeDirectory, target) {
    private val architecture = if (target == Target.MACOS_ARM64) "arm64" else "x86_64"

    override val toolchain: String get() = "macosx-$SYSTEM_VERSION"

    override fun arguments(output: Path, inputs: List<Path>, options: List<String>, keepsSymbols: Boolean, objectCount: Int): List<String> = buildList {
        addAll(listOf("ld64.lld", "-arch", architecture, "-platform_version", "macos", SYSTEM_VERSION, SYSTEM_VERSION))
        addAll(listOf("-o", output.toString(), "-syslibroot", AppleSdk.path, "-dead_strip", "-dead_strip_dylibs", "-O2"))
        OPTIONAL_SYMBOLS.forEach { addAll(listOf("-U", "_sora_$it")) }
        if (!keepsSymbols) addAll(listOf("-S", "-x"))
        if (objectCount > 1) add("-force_load")
        inputs.mapTo(this, Path::toString)
        addAll(options)
        addAll(listOf("-lc++", "-lSystem"))
    }

    private companion object {
        const val SYSTEM_VERSION = "12.0"
        val ARRAYS = listOf("", "boolean_", "byte_", "char_", "short_", "int_", "long_", "float_", "double_", "native_ptr_").map { "${it}array_type" }
        val OPTIONAL_SYMBOLS = ARRAYS + listOf("string_type", "static_objects", "static_references")
    }
}
