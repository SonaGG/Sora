package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import java.nio.file.FileSystems
import java.nio.file.Files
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

    @get:Input
    abstract val libraryName: Property<String>

    @get:Input
    @get:Optional
    abstract val olderFormat: Property<String>

    @get:Input
    abstract val options: ListProperty<String>

    @get:Internal
    abstract val sourceRoot: DirectoryProperty

    @get:Internal
    abstract val commonRoot: DirectoryProperty

    @get:Input
    abstract val leavesOutDescriptions: Property<Boolean>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    init {
        libraryName.convention("programs")
        leavesOutDescriptions.convention(false)
    }

    @TaskAction
    fun compile() {
        val output = outputDirectory.get().asFile
        files.delete { delete(output.listFiles()) }
        processes.exec {
            executable = File(System.getProperty("java.home"), "bin/java").path
            args(HostPlatform.current.stockCompilerArguments)
            args("-Xmx2g", "-Dkonan.home=${kotlinNativeHome.get()}", "-Dfile.encoding=UTF-8", "--enable-native-access=ALL-UNNAMED")
            args("-cp", "${kotlinNativeHome.get()}/konan/lib/kotlin-native-compiler-embeddable.jar")
            args("org.jetbrains.kotlin.cli.utilities.MainKt", "konanc")
            args("@${sourceList().path}")
            libraries.files.forEach { args("-l", it.path) }
            if (sourceRoot.isPresent) args("-Xklib-relative-path-base=${sourceRoot.get().asFile.path}")
            if (commonRoot.isPresent) args(fragmentArguments())
            if (olderFormat.isPresent) args(olderFormatArguments(olderFormat.get()))
            args(options.get())
            args("-target", target.get(), "-p", "library", "-nowarn", "-o", output.resolve(libraryName.get()).path)
        }
        if (leavesOutDescriptions.get()) removeDescriptions(output.resolve("${libraryName.get()}.klib"))
    }

    private fun removeDescriptions(library: File) = FileSystems.newFileSystem(library.toPath()).use { files ->
        Files.delete(files.getPath("default/ir/debugInfo.knd"))
    }

    private fun sourceList(): File = temporaryDir.resolve("sources.txt").apply {
        writeText(sources.files.map { it.path }.sorted().joinToString("\n") { "\"${it.replace('\\', '/')}\"" })
    }

    private fun fragmentArguments(): List<String> {
        val (common, platform) = sources.files.partition { it.startsWith(commonRoot.get().asFile) }
        val paths = common.map { "common:${it.invariantSeparatorsPath}" } + platform.map { "platform:${it.invariantSeparatorsPath}" }
        return listOf("-Xmulti-platform", "-Xfragments=common,platform", "-Xfragment-refines=platform:common") + paths.sorted().map { "-Xfragment-sources=$it" }
    }

    private fun olderFormatArguments(version: String): List<String> {
        val standardLibrary = temporaryDir.resolve("stdlib")
        files.sync {
            from("${kotlinNativeHome.get()}/klib/common/stdlib")
            into(standardLibrary)
        }
        val manifest = standardLibrary.resolve("default/manifest")
        manifest.writeText(manifest.readText().replace(Regex("(?m)^abi_version=.*$"), "abi_version=$version.0"))
        val versions = listOf("-language-version", version, "-api-version", version)
        return listOf("-nostdlib", "-l", standardLibrary.path, "-XXLanguage:+ExportKlibToOlderAbiVersion") + versions
    }
}
