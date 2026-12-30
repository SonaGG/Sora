package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.FileSystemOperations
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

@CacheableTask
abstract class TestInteropTask @Inject constructor(
    private val processes: ExecOperations,
    private val files: FileSystemOperations,
) : DefaultTask() {
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: DirectoryProperty

    @get:Input
    abstract val kotlinNativeHome: Property<String>

    @get:Input
    abstract val compilerFlags: ListProperty<String>

    @get:Input
    abstract val llvmHome: Property<String>

    @get:Input
    abstract val platform: Property<RuntimePlatform>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun compile() {
        val output = outputDirectory.get().asFile
        files.delete { delete(output.listFiles()) }
        val directory = sources.get().asFile
        directory.listFiles().orEmpty().filter { it.extension == "def" }.forEach { compile(directory, it.nameWithoutExtension, output) }
    }

    private fun compile(directory: File, name: String, output: File) {
        if (File(directory, "$name.cpp").isFile) archive(directory, name)
        val home = kotlinNativeHome.get()
        processes.exec {
            workingDir = temporaryDir
            executable = File(System.getProperty("java.home"), "bin/java").path
            args("-Dkonan.home=$home", "-Djava.library.path=$home/konan/nativelib", "--enable-native-access=ALL-UNNAMED")
            args("-cp", "$home/konan/lib/kotlin-native-compiler-embeddable.jar", "org.jetbrains.kotlin.cli.utilities.MainKt", "cinterop")
            args("-def", "$directory/$name.def", "-pkg", name, "-o", output.resolve(name).path, "-target", platform.get().klibName)
            args("-compiler-option", "-I$directory", "-libraryPath", temporaryDir.path)
            val source = File(directory, "$name.cc")
            if (source.isFile) args("-Xccall-mode", "indirect", "-Xcompile-source", source.path, "-Xsource-compiler-option", "-I$directory")
        }
    }

    private fun tool(name: String): String = HostPlatform.current.executable("${llvmHome.get()}/bin/$name")

    private fun archive(directory: File, name: String) {
        val platform = platform.get()
        val compiled = File(temporaryDir, "$name.o").path
        val archive = File(temporaryDir, "lib$name.a").apply { delete() }.path
        processes.exec {
            commandLine(tool("clang++"), "--target=${platform.triple}", *compilerFlags.get().toTypedArray())
            args("-O1", "-c", "$directory/$name.cpp", "-o", compiled)
        }
        processes.exec { commandLine(tool("llvm-ar"), "rcs", archive, compiled) }
    }
}
