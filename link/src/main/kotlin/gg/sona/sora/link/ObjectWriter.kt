package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

internal class ObjectWriter(codegen: NativeCodegen, runtimeDirectory: Path, target: Target) : ProgramLinker(codegen, runtimeDirectory, target) {
    override val toolchain: String get() = "objects"

    override fun arguments(request: LinkRequest): List<String> = listOf(request.inputs.first().toString(), request.output.toString())

    override fun sharedArguments(request: LinkRequest, definitions: Path): List<String> = arguments(request)

    override fun run(arguments: List<String>) {
        val [source, output] = arguments
        Files.copy(Path.of(source), Path.of(output), StandardCopyOption.REPLACE_EXISTING)
    }
}
