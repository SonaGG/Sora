package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.ListProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.Optional
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

@CacheableTask
abstract class NativeBuildTask @Inject constructor(private val processes: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val sourceDirectory: DirectoryProperty

    @get:Input
    abstract val llvmHome: Property<String>

    @get:Input
    abstract val compilerHome: Property<String>

    @get:Input
    @get:Optional
    abstract val macArchitecture: Property<String>

    @get:Input
    @get:Optional
    abstract val visualStudioHome: Property<String>

    @get:Input
    abstract val compilerFlags: ListProperty<String>

    @get:Input
    abstract val keepsSymbols: Property<Boolean>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun build() = if (HostPlatform.current.isWindows) buildWithVisualStudio() else buildWithClang()

    private fun buildWithVisualStudio() {
        val studio = visualStudioHome.orNull ?: VisualStudio.locate()
        val script = temporaryDir.resolve("build.bat")
        val cmake = "\"${VisualStudio.cmake(studio)}\""
        script.writeText(
            listOf(
                "@echo off",
                "call \"$studio/VC/Auxiliary/Build/${VisualStudio.environmentScript}\" >nul || exit /b 1",
                (listOf(cmake) + configuration().map { "\"$it\"" } + "\"-DCMAKE_MAKE_PROGRAM=${VisualStudio.ninja(studio)}\"").joinToString(" ") + " || exit /b 1",
                "$cmake --build \"$intermediate\" || exit /b 1",
            ).joinToString("\r\n"),
        )
        processes.exec { commandLine("cmd", "/c", script.absolutePath) }
    }

    private fun buildWithClang() {
        val flags = compilerFlags.get().joinToString(" ")
        val linker = if (HostPlatform.current.isMac) "--ld-path=/usr/bin/ld" else "-fuse-ld=lld"
        val linkers = listOf("EXE", "SHARED").map { "-DCMAKE_${it}_LINKER_FLAGS=$linker" }
        val compiler = listOf("-DCMAKE_CXX_COMPILER=${compilerHome.get()}/bin/clang++", "-DCMAKE_CXX_FLAGS=$flags") + linkers
        val tools = listOf("ar" to "AR", "ranlib" to "RANLIB").map { (tool, name) -> "-DCMAKE_$name=${compilerHome.get()}/bin/llvm-$tool" }
        processes.exec { commandLine(listOf("cmake") + configuration() + compiler + tools + macOptions()) }
        processes.exec { commandLine("cmake", "--build", intermediate, "--", "-k", "0") }
    }

    private fun macOptions(): List<String> {
        val architecture = macArchitecture.orNull ?: return emptyList()
        return listOf("-DCMAKE_OSX_ARCHITECTURES=$architecture", "-DCMAKE_OSX_DEPLOYMENT_TARGET=12.0")
    }

    private val intermediate: String get() = temporaryDir.resolve("cmake").invariantSeparatorsPath

    private fun configuration(): List<String> = listOf(
        "-S", sourceDirectory.get().asFile.invariantSeparatorsPath,
        "-B", intermediate,
        "-G", "Ninja",
        "-DCMAKE_BUILD_TYPE=Release",
        "-DSORA_SYMBOLS=${if (keepsSymbols.get()) "ON" else "OFF"}",
        "-DSORA_LLVM_HOME=${llvmHome.get()}",
        "-DSORA_OUTPUT=${outputDirectory.get().asFile.invariantSeparatorsPath}",
    )
}
