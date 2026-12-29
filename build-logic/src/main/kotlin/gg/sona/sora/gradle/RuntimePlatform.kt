package gg.sona.sora.gradle

enum class RuntimePlatform(
    val directory: String,
    val klibName: String,
    val triple: String,
    val sysroot: String,
    private val toolchain: String?,
    val sources: List<String>,
    private val flags: List<String>,
    val linkerArguments: List<String>,
    val libraryDirectories: List<String>,
    val libraries: List<String>,
    val isLinux: Boolean,
) {
    WINDOWS_X64(
        directory = "windows-x64",
        klibName = "mingw_x64",
        triple = "x86_64-w64-mingw32",
        sysroot = "msys2-mingw-w64-x86_64-2",
        toolchain = null,
        sources = listOf("windows"),
        flags = emptyList(),
        linkerArguments = listOf(
            "-m", "i386pep", "--entry=sora_start", "--subsystem=console", "--image-base=0x10000000", "--dynamicbase",
            "--disable-high-entropy-va", "--gc-sections", "--icf=all", "--no-insert-timestamp",
        ),
        libraryDirectories = listOf("x86_64-w64-mingw32/lib"),
        libraries = listOf("-lkernel32"),
        isLinux = false,
    ),
    LINUX_X64(
        directory = "linux-x64",
        klibName = "linux_x64",
        triple = "x86_64-unknown-linux-gnu",
        sysroot = "x86_64-unknown-linux-gnu-gcc-8.3.0-glibc-2.19-kernel-4.9-2/x86_64-unknown-linux-gnu/sysroot",
        toolchain = "x86_64-unknown-linux-gnu-gcc-8.3.0-glibc-2.19-kernel-4.9-2",
        sources = listOf("posix", "posix/x64", "linux", "linux/x64"),
        flags = listOf(
            "-fno-pic", "-fno-plt", "-fvisibility=hidden", "-funwind-tables", "-fno-asynchronous-unwind-tables", "-faddrsig",
            "-D_GNU_SOURCE",
        ),
        linkerArguments = listOf(
            "-m", "elf_x86_64", "--entry=sora_entry", "--dynamic-linker=/lib64/ld-linux-x86-64.so.2", "--eh-frame-hdr", "--gc-sections",
            "-z", "nostart-stop-gc", "--icf=safe",
        ),
        libraryDirectories = listOf("lib64", "usr/lib"),
        libraries = listOf("--as-needed", "-lpthread", "-lc", "-lm"),
        isLinux = true,
    ),
    LINUX_ARM64(
        directory = "linux-arm64",
        klibName = "linux_arm64",
        triple = "aarch64-unknown-linux-gnu",
        sysroot = "aarch64-unknown-linux-gnu-gcc-8.3.0-glibc-2.25-kernel-4.9-2/aarch64-unknown-linux-gnu/sysroot",
        toolchain = "aarch64-unknown-linux-gnu-gcc-8.3.0-glibc-2.25-kernel-4.9-2",
        sources = listOf("posix", "posix/arm64", "linux", "linux/arm64"),
        flags = listOf(
            "-fno-pic", "-fno-plt", "-fvisibility=hidden", "-funwind-tables", "-fno-asynchronous-unwind-tables", "-faddrsig",
            "-D_GNU_SOURCE",
        ),
        linkerArguments = listOf(
            "-m", "aarch64linux", "--entry=sora_entry", "--dynamic-linker=/lib/ld-linux-aarch64.so.1", "--eh-frame-hdr", "--gc-sections",
            "-z", "nostart-stop-gc", "--icf=safe",
        ),
        libraryDirectories = listOf("lib64", "usr/lib"),
        libraries = listOf("--as-needed", "-lpthread", "-lc", "-lm"),
        isLinux = true,
    ),
    ;

    val taskSuffix: String = name.split('_').joinToString("") { it.lowercase().replaceFirstChar(Char::uppercase) }

    fun toolchainFlags(dependencies: String): List<String> = listOfNotNull(toolchain?.let { "--gcc-toolchain=$dependencies/$it" })

    fun hostFlags(dependencies: String): List<String> = toolchainFlags(dependencies) + listOf("--sysroot=$dependencies/$sysroot")

    fun compilerFlags(dependencies: String): List<String> = COMMON_FLAGS + flags + toolchainFlags(dependencies)

    private companion object {
        val COMMON_FLAGS = listOf(
            "-std=c++20", "-Os", "-Wall", "-Wextra", "-Werror", "-fno-exceptions", "-fno-rtti", "-fno-stack-protector",
            "-ffunction-sections", "-fdata-sections", "-fno-emulated-tls", "-ftls-model=local-exec",
        )
    }
}
