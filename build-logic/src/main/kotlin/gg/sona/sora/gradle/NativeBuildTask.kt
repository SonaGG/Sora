package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import javax.inject.Inject

abstract class NativeBuildTask @Inject constructor(private val processes: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val sources: ConfigurableFileCollection

    @get:Internal
    abstract val sourceDirectory: DirectoryProperty

    @get:Input
    abstract val llvmHome: Property<String>

    @get:Input
    abstract val visualStudioHome: Property<String>

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun build() {
        val source = sourceDirectory.get().asFile
        val intermediate = temporaryDir.resolve("cmake")
        val tools = "${visualStudioHome.get()}/Common7/IDE/CommonExtensions/Microsoft/CMake"
        val script = temporaryDir.resolve("build.bat")
        script.writeText(
            listOf(
                "@echo off",
                "call \"${visualStudioHome.get()}/VC/Auxiliary/Build/vcvars64.bat\" >nul || exit /b 1",
                "\"$tools/CMake/bin/cmake.exe\" -S \"$source\" -B \"$intermediate\" -G Ninja -DCMAKE_BUILD_TYPE=Release " +
                    "-DCMAKE_MAKE_PROGRAM=\"$tools/Ninja/ninja.exe\" -DSORA_LLVM_HOME=\"${llvmHome.get()}\" " +
                    "-DSORA_OUTPUT=\"${outputDirectory.get().asFile.invariantSeparatorsPath}\" || exit /b 1",
                "\"$tools/CMake/bin/cmake.exe\" --build \"$intermediate\" || exit /b 1",
            ).joinToString("\r\n"),
        )
        processes.exec { commandLine("cmd", "/c", script.absolutePath) }
    }
}
