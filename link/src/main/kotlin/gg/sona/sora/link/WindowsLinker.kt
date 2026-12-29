package gg.sona.sora.link

import gg.sona.sora.codegen.NativeCodegen
import gg.sona.sora.codegen.Target
import java.nio.file.Path

internal class WindowsLinker(codegen: NativeCodegen, runtimeDirectory: Path, dependencies: Path) :
    ProgramLinker(codegen, runtimeDirectory, Target.WINDOWS_X64) {
    private val sysroot = dependencies.resolve(TOOLCHAIN)

    override val toolchain: String get() = TOOLCHAIN

    override fun arguments(output: Path, inputs: List<Path>, options: List<String>, keepsSymbols: Boolean, objectCount: Int): List<String> = buildList {
        addAll(listOf("ld.lld", "-m", "i386pep", "-o", output.toString()))
        addAll(listOf("--entry=sora_start", "--subsystem=console", "--image-base=0x10000000"))
        addAll(listOf("--dynamicbase", "--disable-high-entropy-va", "--gc-sections", "--icf=all", "--no-insert-timestamp"))
        if (!keepsSymbols) add("--strip-all")
        addInputs(inputs, objectCount)
        LIBRARIES.forEach { add("-L${sysroot.resolve(it)}") }
        options.mapTo(this) { if (it == "-lstdc++") STATIC_CXX else it }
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
