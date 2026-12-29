package gg.sona.sora.link

import gg.sona.sora.codegen.CodegenException
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path

internal class MacLinker(codegen: NativeCodegen, runtimeDirectory: Path, target: Target) : ProgramLinker(codegen, runtimeDirectory, target) {
    private val architecture = if (target == Target.MACOS_ARM64) "arm64" else "x86_64"

    override val toolchain: String get() = "macosx-$SYSTEM_VERSION"

    override fun run(arguments: List<String>) {
        val process = ProcessBuilder(arguments).redirectErrorStream(true).start()
        val output = process.inputReader().use { it.readText().trim() }
        if (process.waitFor() != 0) throw CodegenException(output)
    }

    override fun arguments(request: LinkRequest): List<String> = buildList {
        addAll(listOf("/usr/bin/ld", "-arch", architecture, "-platform_version", "macos", SYSTEM_VERSION, SYSTEM_VERSION))
        addAll(listOf("-o", request.output.toString(), "-syslibroot", AppleSdk.path, "-dead_strip", "-dead_strip_dylibs"))
        OPTIONAL_SYMBOLS.forEach { addAll(listOf("-U", "_sora_$it")) }
        if (!request.keepsSymbols) addAll(listOf("-S", "-x"))
        if (request.objectCount > 1) add("-force_load")
        request.inputs.mapTo(this, Path::toString)
        addAll(request.options)
        addAll(listOf("-lc++", "-lSystem"))
    }

    private companion object {
        const val SYSTEM_VERSION = "12.0"
        val ARRAYS = listOf("", "boolean_", "byte_", "char_", "short_", "int_", "long_", "float_", "double_", "native_ptr_").map { "${it}array_type" }
        val OPTIONAL_SYMBOLS = ARRAYS + listOf("string_type", "static_objects", "static_references")
    }
}
