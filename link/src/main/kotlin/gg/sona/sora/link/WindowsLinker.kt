package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path

internal class WindowsLinker(codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path) :
    ProgramLinker(codegen, runtimeDirectory, Target.WINDOWS_X64) {
    private val sysroot = dependencies.resolve(TOOLCHAIN)

    override val toolchain: String get() = TOOLCHAIN

    override fun arguments(request: LinkRequest): List<String> = arguments(request, listOf("--entry=sora_start", "--subsystem=console"))

    override fun sharedArguments(request: LinkRequest, definitions: Path): List<String> =
        arguments(request, listOf("-shared", "--entry=sora_load", definitions.toString()))

    private fun arguments(request: LinkRequest, kind: List<String>): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", "i386pep", "-o", request.output.toString(), "--image-base=0x10000000"))
        addAll(kind)
        addAll(listOf("--dynamicbase", "--disable-high-entropy-va", "--gc-sections", "--icf=all", "--no-insert-timestamp"))
        if (!request.keepsSymbols) add("--strip-all")
        addInputs(request.inputs, request.objectCount)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        request.options.mapTo(this) { if (it == "-lstdc++") STATIC_CXX else it }
        addAll(SYSTEM_LIBRARIES)
    }

    private companion object {
        const val STATIC_CXX = "-l:libstdc++.a"
        const val TOOLCHAIN = "msys2-mingw-w64-x86_64-2"
        val LIBRARIES = listOf("x86_64-w64-mingw32/lib", "lib", "lib/gcc/x86_64-w64-mingw32/9.2.0")
        val SYSTEM_LIBRARIES = listOf(
            STATIC_CXX, "-lgcc_eh", "-l:libwinpthread.a", "-lmingw32", "-lmoldname", "-lmingwex", "-lgcc", "-lmsvcrt", "-lbcrypt", "-ladvapi32", "-lshell32",
            "-luser32", "-lkernel32",
        )
    }
}
