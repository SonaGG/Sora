package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

@CacheableTask
abstract class RuntimeBuildTask @Inject constructor(
    private val processes: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Input
    abstract val llvmHome: Property<String>

    @get:Input
    abstract val sysroot: Property<String>

    @get:Input
    abstract val triple: Property<String>

    @get:Input
    abstract val flags: ListProperty<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun build() {
        val output = outputDirectory.get().asFile
        files.delete { delete(output.listFiles()) }
        val (headers, units) = sources.files.partition { it.extension == "h" }
        val includes = headers.map { it.parent }.distinct().flatMap { listOf("-iquote", it) }
        val objects = units.map { compile(it, includes) }
        processes.exec {
            executable = HostPlatform.current.executable("${llvmHome.get()}/bin/llvm-ar")
            args("rcsD", output.resolve("libsora.a").absolutePath)
            args(objects.map(File::getAbsolutePath))
        }
    }

    private fun compile(source: File, includes: List<String>): File {
        val output = temporaryDir.resolve("${source.name}.o")
        processes.exec {
            executable = HostPlatform.current.executable("${llvmHome.get()}/bin/clang++")
            args("-target", triple.get(), "--sysroot=${sysroot.get()}")
            args(flags.get())
            args(includes)
            args("-c", source.absolutePath, "-o", output.absolutePath)
        }
        return output
    }
}
