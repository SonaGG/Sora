package gg.sona.sora.codegen

enum class Target(val triple: String, val baselineCpu: String) {
    WINDOWS_X64("x86_64-w64-windows-gnu", "x86-64-v2"),
    WINDOWS_ARM64("aarch64-w64-windows-gnu", "generic"),
    LINUX_X64("x86_64-unknown-linux-gnu", "x86-64-v2"),
    LINUX_ARM64("aarch64-unknown-linux-gnu", "generic"),
    MACOS_X64("x86_64-apple-macosx12.0.0", "x86-64-v2"),
    MACOS_ARM64("arm64-apple-macosx12.0.0", "apple-m1"),
}
