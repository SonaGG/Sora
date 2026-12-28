package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import java.lang.foreign.MemorySegment
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.deleteIfExists

class WindowsLinker(
    private val codegen: NativeCodegen,
    private val runtimeDirectory: Path,
    private val sysroot: Path,
) {
    fun link(
        objects: List<ByteArray>,
        output: Path,
        archives: List<MemorySegment> = emptyList(),
        options: List<String> = emptyList(),
        keepsSymbols: Boolean = false,
    ) {
        val inputs = ArrayList<Path>()
        try {
            objects.forEach { inputs.add(temporary(".o", ByteBuffer.wrap(it))) }
            archives.forEach { inputs.add(temporary(".a", it.asByteBuffer())) }
            codegen.link(arguments(output, inputs.plusElement(runtimeDirectory.resolve(RUNTIME)), options, keepsSymbols))
        } finally {
            inputs.forEach(Path::deleteIfExists)
        }
    }

    private fun temporary(extension: String, contents: ByteBuffer): Path {
        val file = Files.createTempFile("sora", extension)
        FileChannel.open(file, StandardOpenOption.WRITE).use { channel -> while (contents.hasRemaining()) channel.write(contents) }
        return file
    }

    private fun arguments(output: Path, inputs: List<Path>, options: List<String>, keepsSymbols: Boolean): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", "i386pep", "-o", output.toString()))
        addAll(listOf("--entry=sora_start", "--subsystem=console", "--image-base=0x10000000"))
        addAll(listOf("--dynamicbase", "--disable-high-entropy-va", "--gc-sections", "--icf=all", "--no-insert-timestamp"))
        if (!keepsSymbols) add("--strip-all")
        inputs.mapTo(this, Path::toString)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        addAll(LinkerOptions.of(options))
        addAll(SYSTEM_LIBRARIES)
    }

    private companion object {
        const val RUNTIME = "libsora.a"
        val LIBRARIES = listOf("x86_64-w64-mingw32/lib", "lib", "lib/gcc/x86_64-w64-mingw32/9.2.0")
        val SYSTEM_LIBRARIES = listOf("-lmingw32", "-lmingwex", "-lgcc", "-lmsvcrt", "-lkernel32")
    }
}
