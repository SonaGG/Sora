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
import javax.inject.Inject

abstract class RuntimeTestTask @Inject constructor(private val processes: ExecOperations) : DefaultTask() {
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val tests: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val runtime: ConfigurableFileCollection

    @get:Input
    abstract val llvmHome: Property<String>

    @get:Input
    abstract val sysroot: Property<String>

    @get:OutputFile
    abstract val executable: RegularFileProperty

    @TaskAction
    fun test() {
        val program = executable.get().asFile.path
        processes.exec {
            executable = "${llvmHome.get()}/bin/ld.lld"
            args("-m", "i386pep", "-o", program, "--entry=sora_start", "--subsystem=console", "--image-base=0x10000000")
            args("--dynamicbase", "--disable-high-entropy-va", "--gc-sections", "--icf=all", "--no-insert-timestamp")
            args("--whole-archive")
            args(tests.asFileTree.files.map { it.path })
            args("--no-whole-archive")
            args(runtime.asFileTree.files.map { it.path })
            args("-L", "${sysroot.get()}/x86_64-w64-mingw32/lib", "-lkernel32")
        }
        processes.exec {
            executable = program
            standardInput = INPUT.byteInputStream()
        }
    }

    private companion object {
        val INPUT = "first\r\n\ncaf\u00E9 \u4F60\n${"x".repeat(20000)}\r\nlast"
    }
}
