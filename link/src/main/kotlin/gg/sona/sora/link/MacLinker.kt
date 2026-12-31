package gg.sona.sora.link

import gg.sona.sora.codegen.CodegenException
import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

internal class MacLinker(codegen: NativeCodegen, runtimeDirectory: Path, target: Target) : ProgramLinker(codegen, runtimeDirectory, target) {
    private val architecture = if (target == Target.MACOS_ARM64) "arm64" else "x86_64"

    override val toolchain: String get() = "macosx-$SYSTEM_VERSION"

    override val archive: ObjectArchive get() = ObjectArchive.apple

    override fun run(arguments: List<String>) {
        val process = ProcessBuilder(arguments).redirectErrorStream(true).start()
        val output = process.inputReader().use { it.readText().trim() }
        if (process.waitFor() != 0) throw CodegenException(output)
    }

    override fun finish(request: LinkRequest) {
        if (!request.keepsSymbols) return
        if (architecture == "arm64") moveProgram(request.output)
        run(listOf("/usr/bin/dsymutil", "--oso-prepend-path", "${request.directory}", "-o", "${request.output}.dSYM", request.output.toString()))
    }

    private fun moveProgram(program: Path) {
        val contents = program.readBytes()
        val image = MachImage(contents)
        if (!image.isProgram) return
        image.move(IMAGE_BASE - MachImage.PROGRAM_START)
        program.writeBytes(contents)
        if (image.isSigned) run(listOf("/usr/bin/codesign", "--force", "--sign", "-", "--identifier", "${program.fileName}", program.toString()))
    }

    override fun arguments(request: LinkRequest): List<String> = arguments(request, emptyList())

    override fun exportList(names: List<String>): String = names.joinToString("\n") { "_$it" }

    override fun sharedArguments(request: LinkRequest, definitions: Path): List<String> =
        arguments(request, listOf("-dylib", "-u", "_sora_load", "-install_name", "@rpath/${request.output.fileName}", "-exported_symbols_list", definitions.toString()))

    private fun arguments(request: LinkRequest, kind: List<String>): List<String> = buildList {
        addAll(listOf("/usr/bin/ld", "-arch", architecture, "-platform_version", "macos", SYSTEM_VERSION, SYSTEM_VERSION))
        addAll(kind)
        if (architecture == "arm64") addAll(listOf("-no_fixup_chains", "-bind_at_load"))
        addAll(listOf("-o", request.output.toString(), "-syslibroot", AppleSdk.path, "-dead_strip", "-dead_strip_dylibs"))
        (OptionalSymbols.names + ObjectiveSymbols.names).forEach { addAll(listOf("-U", "_$it")) }
        addAll(if (request.keepsSymbols) listOf("-oso_prefix", "${request.directory}") else listOf("-S", "-x"))
        if (request.objectCount > 1) add("-force_load")
        request.inputs.mapTo(this, Path::toString)
        addAll(request.options)
        addAll(listOf("-lc++", "-lSystem", AppleSdk.compilerLibrary))
    }

    private companion object {
        const val SYSTEM_VERSION = "12.0"
        const val IMAGE_BASE = 1L shl 40
    }
}
