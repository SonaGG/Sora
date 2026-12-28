package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

@CacheableTask
abstract class TestProgramsTask @Inject constructor(
    private val processes: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val libraries: ConfigurableFileCollection

    @get:Input
    abstract val kotlinNativeHome: Property<String>

    @get:Input
    abstract val target: Property<String>

    @get:Internal
    abstract val sourceRoot: DirectoryProperty

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun compile() {
        val output = outputDirectory.get().asFile
        files.delete { delete(output.listFiles()) }
        processes.exec {
            executable = File(System.getProperty("java.home"), "bin/java").path
            args("-Xmx2g", "-Dkonan.home=${kotlinNativeHome.get()}", "-Dfile.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED")
            args("-cp", "${kotlinNativeHome.get()}/konan/lib/kotlin-native-compiler-embeddable.jar")
            args("org.jetbrains.kotlin.cli.utilities.MainKt", "konanc")
            args(sources.files.map { it.path }.sorted())
            libraries.files.forEach { args("-l", it.path) }
            if (sourceRoot.isPresent) args("-Xklib-relative-path-base=${sourceRoot.get().asFile.path}")
            args("-target", target.get(), "-p", "library", "-nowarn", "-o", output.resolve("programs").path)
        }
    }
}
