package gg.sona.sora.compiler

import gg.sona.sora.lower.ExportedFunction
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.nameWithoutExtension

internal object ExportHeader {
    fun of(output: Path): Path = output.resolveSibling("${output.nameWithoutExtension}_api.h")

    fun write(output: Path, functions: List<ExportedFunction>): Path {
        val content = buildString {
            append("#pragma once\n\n#include <stdbool.h>\n#include <stdint.h>\n\n#ifdef __cplusplus\nextern \"C\" {\n#endif\n\n")
            functions.forEach { append(it).append('\n') }
            append("\n#ifdef __cplusplus\n}\n#endif\n")
        }
        return Files.writeString(of(output), content)
    }
}
