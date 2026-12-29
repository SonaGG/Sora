package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.process.ExecOperations
import java.io.File
import javax.inject.Inject

abstract class RuntimeTestTask @Inject constructor(private val processes: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tests: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val runtime: ConfigurableFileCollection

    @get:Input
    abstract val platform: Property<RuntimePlatform>

    @get:Input
    abstract val llvmHome: Property<String>

    @get:Input
    abstract val sysroot: Property<String>

    @get:Input
    abstract val linuxDistribution: Property<String>

    @get:OutputFile
    abstract val executable: RegularFileProperty

    @TaskAction
    fun test() {
        val program = executable.get().asFile
        link(program)
        if (platform.get() == HostPlatform.current.runtime || platform.get().isMac && HostPlatform.current.isMac) return run(program, listOf(program.path))
        if (!platform.get().isLinux || !HostPlatform.current.isWindows) return logger.warn("Skipped the ${platform.get()} runtime test on ${HostPlatform.current}")
        val host = LinuxHost(linuxDistribution.get())
        if (host.isAvailable()) return run(program, host.command(program.parentFile, "./${program.name}"))
        logger.warn("Skipped the Linux runtime test: the WSL distribution ${linuxDistribution.get()} does not start")
    }

    private fun link(program: File) {
        val platform = platform.get()
        if (platform.isMac) return linkForMac(program, platform)
        processes.exec {
            executable = HostPlatform.current.executable("${llvmHome.get()}/bin/ld.lld")
            args(platform.linkerArguments)
            args("-o", program.path, "--sysroot=${sysroot.get()}")
            args("--whole-archive")
            args(tests.asFileTree.files.map { it.path })
            args("--no-whole-archive")
            args(runtime.asFileTree.files.map { it.path })
            platform.libraryDirectories.forEach { args("-L${sysroot.get()}/$it") }
            args(platform.libraries)
        }
    }

    private fun linkForMac(program: File, platform: RuntimePlatform) {
        processes.exec {
            executable = "/usr/bin/ld"
            args(platform.linkerArguments)
            args("-o", program.path, "-syslibroot", sysroot.get())
            tests.asFileTree.files.forEach { args("-force_load", it.path) }
            args(runtime.asFileTree.files.map { it.path })
            args(platform.libraries)
        }
    }

    private fun run(program: File, command: List<String>) {
        processes.exec {
            workingDir = program.parentFile
            commandLine(command)
            standardInput = INPUT.byteInputStream()
        }
    }

    private companion object {
        val INPUT = "first\r\n\ncaf\u00E9 \u4F60\n${"x".repeat(20000)}\r\nlast"
    }
}
