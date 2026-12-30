package gg.sona.sora.plugin

internal enum class Host(val sora: String, val kotlin: String) {
    WINDOWS_X64("windows-x64", "windows-x86_64"),
    LINUX_X64("linux-x64", "linux-x86_64"),
    MACOS_ARM64("macos-arm64", "macos-aarch64"),
    MACOS_X64("macos-x64", "macos-x86_64"),
    ;

    val isWindows: Boolean get() = this == WINDOWS_X64

    val archive: String get() = if (isWindows) "zip" else "tar.gz"

    val artifact: String get() = if (sora.startsWith("macos")) "sora-distribution-macos" else "sora-distribution"

    fun hasKotlin(version: String): Boolean = this != MACOS_X64 || version.startsWith("2.4.")

    companion object {
        val current: Host?
            get() {
                val system = System.getProperty("os.name").lowercase()
                val isArm = System.getProperty("os.arch") in setOf("aarch64", "arm64")
                return when {
                    system.startsWith("mac") -> if (isArm) MACOS_ARM64 else MACOS_X64
                    isArm -> null
                    system.startsWith("windows") -> WINDOWS_X64
                    system.startsWith("linux") -> LINUX_X64
                    else -> null
                }
            }
    }
}
