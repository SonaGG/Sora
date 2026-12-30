package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.lang.foreign.MemorySegment
import java.nio.ByteBuffer
import java.nio.channels.FileChannel
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardOpenOption
import java.nio.file.attribute.FileTime
import kotlin.io.path.ExperimentalPathApi
import kotlin.io.path.deleteRecursively
import kotlin.io.path.setLastModifiedTime

abstract class ProgramLinker internal constructor(
    private val codegen: NativeCodegen,
    runtimeDirectory: Path,
    target: Target,
) {
    private val runtimes: Path = runtimeDirectory.resolve(target.directory)

    fun runtime(collects: Boolean = true): Path = (if (collects) runtimes else runtimes.resolve(MANUAL)).resolve(RUNTIME)

    abstract val toolchain: String

    internal open val archive: ObjectArchive get() = ObjectArchive.common

    @OptIn(ExperimentalPathApi::class)
    fun link(
        objects: List<ByteArray>,
        output: Path,
        archives: List<MemorySegment> = emptyList(),
        options: List<String> = emptyList(),
        keepsSymbols: Boolean = false,
        exports: List<String> = emptyList(),
        collects: Boolean = true,
    ) {
        val directory = Files.createTempDirectory("sora")
        try {
            val program = if (objects.size == 1) directory.write("program.o", ByteBuffer.wrap(objects.single())) else directory.write("program.a", archive.of(objects))
            val libraries = archives.mapIndexed { index, contents -> directory.write("library$index.a", contents.asByteBuffer()) }
            val request = LinkRequest(output, directory, (listOf(program) + libraries).plusElement(runtime(collects)), LinkerOptions.of(options), keepsSymbols, objects.size)
            if (exports.isEmpty()) {
                run(arguments(request))
                return finish(request)
            }
            val definitions = directory.write("exports.def", ByteBuffer.wrap(exportList(exports).encodeToByteArray()))
            run(sharedArguments(request, definitions))
            finish(request)
        } finally {
            directory.deleteRecursively()
        }
    }

    internal open fun run(arguments: List<String>) = codegen.link(arguments)

    internal open fun finish(request: LinkRequest) = Unit

    internal abstract fun arguments(request: LinkRequest): List<String>

    internal open fun exportList(names: List<String>): String = names.joinToString("\n", "EXPORTS\n")

    internal abstract fun sharedArguments(request: LinkRequest, definitions: Path): List<String>

    protected fun MutableList<String>.addInputs(inputs: List<Path>, objectCount: Int) {
        if (objectCount == 1) add(inputs.first().toString()) else addAll(listOf("--whole-archive", inputs.first().toString(), "--no-whole-archive"))
        inputs.drop(1).mapTo(this, Path::toString)
    }

    private fun Path.write(name: String, contents: ByteBuffer): Path {
        val file = resolve(name)
        FileChannel.open(file, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE).use { channel -> while (contents.hasRemaining()) channel.write(contents) }
        return file.setLastModifiedTime(CREATION)
    }

    companion object {
        private const val RUNTIME = "libsora.a"
        private const val MANUAL = "manual"
        private val CREATION = FileTime.fromMillis(0)

        fun writingObjects(target: Target, codegen: NativeCodegen, runtimeDirectory: Path): ProgramLinker =
            ObjectWriter(codegen, runtimeDirectory, target)

        fun of(target: Target, codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path): ProgramLinker = when (target) {
            Target.WINDOWS_X64 -> WindowsLinker(codegen, runtimeDirectory, dependencies)
            Target.LINUX_X64, Target.LINUX_ARM64 -> LinuxLinker(codegen, runtimeDirectory, dependencies, target)
            Target.MACOS_ARM64, Target.MACOS_X64 -> MacLinker(codegen, runtimeDirectory, target)
            else -> throw IllegalArgumentException("Sora can not link programs for $target yet")
        }
    }
}
