package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path

internal class LinuxLinker(codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path) :
    ProgramLinker(codegen, runtimeDirectory, Target.LINUX_X64) {
    private val root = dependencies.resolve(TOOLCHAIN)
    private val sysroot = root.resolve("x86_64-unknown-linux-gnu/sysroot")

    override val toolchain: String get() = TOOLCHAIN

    override fun arguments(output: Path, inputs: List<Path>, options: List<String>, keepsSymbols: Boolean, objectCount: Int): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", "elf_x86_64", "-o", output.toString(), "--sysroot=$sysroot"))
        addAll(listOf("--entry=sora_entry", "--dynamic-linker=/lib64/ld-linux-x86-64.so.2", "--no-pie"))
        addAll(listOf("--gc-sections", "--icf=safe", "--build-id=none", "--hash-style=gnu", "--eh-frame-hdr", "--as-needed", "-O2"))
        addAll(listOf("-z", "nostart-stop-gc", "-z", "now", "-z", "norelro", "-z", "nodynamic-undefined-weak"))
        if (!keepsSymbols) addAll(listOf("--strip-all", "-z", "nosectionheader"))
        addInputs(inputs, objectCount)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        add("-L${root.resolve("lib/gcc/x86_64-unknown-linux-gnu/8.3.0")}")
        addAll(options)
        addAll(SYSTEM_LIBRARIES)
    }

    private companion object {
        const val TOOLCHAIN = "x86_64-unknown-linux-gnu-gcc-8.3.0-glibc-2.19-kernel-4.9-2"
        val LIBRARIES = listOf("lib64", "usr/lib64", "usr/lib")
        val SYSTEM_LIBRARIES = listOf("-Bstatic", "-lstdc++", "-lgcc", "-lgcc_eh", "-Bdynamic", "-ldl", "-lm", "-lpthread", "-lc")
    }
}
