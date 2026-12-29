package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.lang.foreign.MemorySegment
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import kotlin.io.path.deleteIfExists

abstract class ProgramLinker internal constructor(
    private val codegen: NativeCodegen,
    runtimeDirectory: Path,
    target: Target,
) {
    val runtime: Path = runtimeDirectory.resolve(target.directory).resolve(RUNTIME)

    abstract val toolchain: String

    fun link(
        objects: List<ByteArray>,
        output: Path,
        archives: List<MemorySegment> = emptyList(),
        options: List<String> = emptyList(),
        keepsSymbols: Boolean = false,
    ) {
        val inputs = ArrayList<Path>()
        try {
            val program = if (objects.size == 1) temporary(".o", ByteBuffer.wrap(objects.single())) else temporary(".a", ObjectArchive.of(objects))
            inputs.add(program)
            archives.forEach { inputs.add(temporary(".a", it.asByteBuffer())) }
            inputs.plusElement(runtime).let {
                codegen.link(arguments(output, it, LinkerOptions.of(options), keepsSymbols, objects.size))
            }
        } finally {
            inputs.forEach(Path::deleteIfExists)
        }
    }

    protected abstract fun arguments(output: Path, inputs: List<Path>, options: List<String>, keepsSymbols: Boolean, objectCount: Int): List<String>

    protected fun MutableList<String>.addInputs(inputs: List<Path>, objectCount: Int) {
        if (objectCount == 1) add(inputs.first().toString()) else addAll(listOf("--whole-archive", inputs.first().toString(), "--no-whole-archive"))
        inputs.drop(1).mapTo(this, Path::toString)
    }

    private fun temporary(extension: String, contents: ByteBuffer): Path {
        val file = Files.createTempFile("sora", extension)
        FileChannel.open(file, StandardOpenOption.WRITE).use { channel -> while (contents.hasRemaining()) channel.write(contents) }
        return file
    }

    companion object {
        private const val RUNTIME = "libsora.a"

        fun of(target: Target, codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path): ProgramLinker = when (target) {
            Target.WINDOWS_X64 -> WindowsLinker(codegen, runtimeDirectory, dependencies)
            Target.LINUX_X64, Target.LINUX_ARM64 -> LinuxLinker(codegen, runtimeDirectory, dependencies, target)
            Target.MACOS_ARM64 -> MacLinker(codegen, runtimeDirectory, target)
            else -> throw IllegalArgumentException("Sora can not link programs for $target yet")
        }
    }
}
