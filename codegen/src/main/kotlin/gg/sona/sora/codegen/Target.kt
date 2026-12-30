package gg.sona.sora.codegen

enum class Target(val triple: String, val baselineCpu: String, val klibName: String) {
    WINDOWS_X64("x86_64-w64-windows-gnu", "x86-64-v2", "mingw_x64"),
    WINDOWS_ARM64("aarch64-w64-windows-gnu", "generic", "mingw_x64"),
    LINUX_X64("x86_64-unknown-linux-gnu", "x86-64-v2", "linux_x64"),
    LINUX_ARM64("aarch64-unknown-linux-gnu", "generic", "linux_arm64"),
    MACOS_X64("x86_64-apple-macosx12.0.0", "x86-64-v2", "macos_x64"),
    MACOS_ARM64("arm64-apple-macosx12.0.0", "apple-m1", "macos_arm64"),
    ;

    val isWindows: Boolean get() = name.startsWith("WINDOWS")

    val isMac: Boolean get() = name.startsWith("MACOS")

    val extension: String get() = if (isWindows) ".exe" else ".kexe"

    val sharedExtension: String get() = if (isWindows) ".dll" else if (isMac) ".dylib" else ".so"

    val directory: String get() = name.lowercase().replace('_', '-')

    companion object {
        val host: Target by lazy {
            val system = System.getProperty("os.name").lowercase()
            val family = if (system.startsWith("windows")) "WINDOWS" else if (system.startsWith("mac")) "MACOS" else "LINUX"
            valueOf("${family}_${if (System.getProperty("os.arch") in setOf("aarch64", "arm64")) "ARM64" else "X64"}")
        }

        fun ofKlib(name: String): Target = host.takeIf { it.klibName == name } ?: entries.first { it.klibName == name }
    }
}
