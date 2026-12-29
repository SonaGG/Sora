package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path

internal class LinuxLinker(codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path, target: Target) :
    ProgramLinker(codegen, runtimeDirectory, target) {
    private val machine = if (target == Target.LINUX_ARM64) LinuxMachine.ARM64 else LinuxMachine.X64
    private val root = dependencies.resolve(machine.toolchain)
    private val sysroot = root.resolve("${machine.gnuTriple}/sysroot")

    override val toolchain: String get() = machine.toolchain

    override fun arguments(request: LinkRequest): List<String> =
        arguments(request, listOf("--entry=sora_entry", "--dynamic-linker=${machine.loader}", "--no-pie"))

    override fun exportList(names: List<String>): String = names.joinToString("", "{ global: ", "local: *; };") { "$it; " }

    override fun sharedArguments(request: LinkRequest, definitions: Path): List<String> {
        val name = "-soname=${request.output.fileName}"
        val start = listOf("-shared", "-init=sora_load", "--undefined=sora_load", "-Bsymbolic", "-z", "nodelete", name)
        return arguments(request, start + "--version-script=$definitions")
    }

    private fun arguments(request: LinkRequest, kind: List<String>): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", machine.emulation, "-o", request.output.toString(), "--sysroot=$sysroot"))
        addAll(kind)
        addAll(listOf("--gc-sections", "--icf=safe", "--build-id=none", "--hash-style=gnu", "--eh-frame-hdr", "--as-needed", "-O2"))
        addAll(listOf("-z", "nostart-stop-gc", "-z", "now", "-z", "norelro", "-z", "nodynamic-undefined-weak"))
        if (!request.keepsSymbols) addAll(if ("-shared" in kind) listOf("--strip-all") else listOf("--strip-all", "-z", "nosectionheader"))
        addInputs(request.inputs, request.objectCount)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        add("-L${root.resolve("lib/gcc/${machine.gnuTriple}/8.3.0")}")
        addAll(request.options)
        addAll(SYSTEM_LIBRARIES)
    }

    private companion object {
        val LIBRARIES = listOf("lib64", "usr/lib64", "usr/lib")
        val SYSTEM_LIBRARIES = listOf("-Bstatic", "-lstdc++", "-lgcc", "-lgcc_eh", "-Bdynamic", "-ldl", "-lm", "-lpthread", "-lc")
    }
}
