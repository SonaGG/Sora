package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.ByteBuffer
import java.nio.file.Files
import java.nio.file.Path
import kotlin.io.path.readBytes
import kotlin.io.path.writeBytes

internal class LinuxLinker(codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path) :
    ProgramLinker(codegen, runtimeDirectory, Target.LINUX_X64) {
    private val root = dependencies.resolve(TOOLCHAIN)
    private val sysroot = root.resolve("x86_64-unknown-linux-gnu/sysroot")
    private val compilerLibraries = root.resolve("lib/gcc/x86_64-unknown-linux-gnu/8.3.0")

    private val systemLibraries by lazy {
        val shared = sysroot.resolve("lib64")
        val static = sysroot.resolve("usr/lib64")
        listOf("-Bstatic", "-lstdc++", uncompressed(compilerLibraries.resolve("libgcc.a")), uncompressed(compilerLibraries.resolve("libgcc_eh.a"))) +
            listOf("-Bdynamic", "-ldl", "-lm") +
            listOf("${shared.resolve("libpthread.so.0")}", uncompressed(static.resolve("libpthread_nonshared.a"))) +
            listOf("${shared.resolve("libc.so.6")}", uncompressed(static.resolve("libc_nonshared.a")), "${shared.resolve("ld-linux-x86-64.so.2")}")
    }

    override val toolchain: String get() = TOOLCHAIN

    override fun arguments(output: Path, inputs: List<Path>, options: List<String>, keepsSymbols: Boolean, objectCount: Int): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", "elf_x86_64", "-o", output.toString(), "--sysroot=$sysroot"))
        addAll(listOf("--entry=sora_entry", "--dynamic-linker=/lib64/ld-linux-x86-64.so.2", "--no-pie"))
        addAll(listOf("--gc-sections", "--icf=safe", "--build-id=none", "--hash-style=gnu", "--eh-frame-hdr", "--as-needed", "-O2"))
        addAll(listOf("-z", "nostart-stop-gc", "-z", "now", "-z", "norelro", "-z", "nodynamic-undefined-weak"))
        if (!keepsSymbols) addAll(listOf("--strip-all", "-z", "nosectionheader"))
        addInputs(inputs, objectCount)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        add("-L$compilerLibraries")
        addAll(options)
        addAll(systemLibraries)
    }

    override fun prepare(archive: ByteBuffer): ByteBuffer = CompressedSections.exclude(archive)

    private fun uncompressed(library: Path): String {
        val copy = Files.createTempFile("sora", ".a")
        copy.toFile().deleteOnExit()
        copy.writeBytes(CompressedSections.exclude(ByteBuffer.wrap(library.readBytes())).array())
        return copy.toString()
    }

    private companion object {
        const val TOOLCHAIN = "x86_64-unknown-linux-gnu-gcc-8.3.0-glibc-2.19-kernel-4.9-2"
        val LIBRARIES = listOf("lib64", "usr/lib64", "usr/lib")
    }
}
