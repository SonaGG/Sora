package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.deleteIfExists
import kotlin.io.path.writeBytes

class WindowsLinker(
    private val codegen: NativeCodegen,
    private val runtimeDirectory: Path,
    private val sysroot: Path,
) {
    fun link(objects: List<ByteArray>, output: Path, options: List<String> = emptyList()) {
        val inputs = objects.map { contents -> Files.createTempFile("sora", ".o").apply { writeBytes(contents) } }
        try {
            codegen.link(arguments(output, inputs.plusElement(runtimeDirectory.resolve(RUNTIME)), options))
        } finally {
            inputs.forEach(Path::deleteIfExists)
        }
    }

    private fun arguments(output: Path, inputs: List<Path>, options: List<String>): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", "i386pep", "-o", output.toString()))
        addAll(listOf("--entry=sora_start", "--subsystem=console", "--image-base=0x10000000"))
        addAll(listOf("--dynamicbase", "--disable-high-entropy-va", "--gc-sections", "--icf=all", "--strip-all", "--no-insert-timestamp"))
        inputs.mapTo(this, Path::toString)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        addAll(LinkerOptions.of(options))
        addAll(SYSTEM_LIBRARIES)
    }

    private companion object {
        const val RUNTIME = "libsora.a"
        val LIBRARIES = listOf("x86_64-w64-mingw32/lib", "lib")
        val SYSTEM_LIBRARIES = listOf("-lmingw32", "-lmingwex", "-lmsvcrt", "-lkernel32")
    }
}
