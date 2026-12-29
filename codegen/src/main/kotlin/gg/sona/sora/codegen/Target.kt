package gg.sona.sora.codegen

enum class Target(val triple: String, val baselineCpu: String, val klibName: String) {
    WINDOWS_X64("x86_64-w64-windows-gnu", "x86-64-v2", "mingw_x64"),
    WINDOWS_ARM64("aarch64-w64-windows-gnu", "generic", "mingw_x64"),
    LINUX_X64("x86_64-unknown-linux-gnu", "x86-64-v2", "linux_x64"),
    LINUX_ARM64("aarch64-unknown-linux-gnu", "generic", "linux_arm64"),
    MACOS_X64("x86_64-apple-macosx12.0.0", "x86-64-v2", "macos_x64"),
    MACOS_ARM64("arm64-apple-macosx12.0.0", "apple-m1", "macos_arm64"),
    ;

    val extension: String get() = if (name.startsWith("WINDOWS")) ".exe" else ".kexe"
    val sharedExtension: String get() = if (name.startsWith("WINDOWS")) ".dll" else ".so"

    val directory: String get() = name.lowercase().replace('_', '-')
}
