package gg.sona.sora.gradle

enum class HostPlatform(val runtime: RuntimePlatform, val kotlinNative: String, val llvm: String) {
    WINDOWS_X64(RuntimePlatform.WINDOWS_X64, "windows-x86_64", "llvm-21-x86_64-windows-dev-150"),
    LINUX_X64(RuntimePlatform.LINUX_X64, "linux-x86_64", "llvm-21-x86_64-linux-dev-116"),
    LINUX_ARM64(RuntimePlatform.LINUX_ARM64, "linux-x86_64", "llvm-21.1.8-aarch64-linux"),
    MACOS_ARM64(RuntimePlatform.MACOS_ARM64, "macos-aarch64", "llvm-21-aarch64-macos-dev-97"),
    MACOS_X64(RuntimePlatform.MACOS_X64, "macos-x86_64", "llvm-21-x86_64-macos-dev-83"),
    ;

    val isWindows: Boolean get() = name.startsWith("WINDOWS")
    val isLinux: Boolean get() = name.startsWith("LINUX")
    val isMac: Boolean get() = name.startsWith("MACOS")
    val macArchitecture: String get() = if (name.endsWith("ARM64")) "arm64" else "x86_64"

    val stockCompilerArguments: List<String> get() = if (name.endsWith("ARM64") && !name.startsWith("MACOS")) listOf("-Dos.arch=amd64") else emptyList()

    val kotlinNativeDirectory: String get() = "kotlin-native-prebuilt-$kotlinNative-$KOTLIN_VERSION"

    val defaultTargets: List<RuntimePlatform>
        get() = if (this == WINDOWS_X64) listOf(RuntimePlatform.WINDOWS_X64, RuntimePlatform.LINUX_X64) else listOf(runtime)

    fun executable(path: String): String = if (isWindows) "$path.exe" else path

    companion object {
        const val KOTLIN_VERSION = "2.4.21"

        val current: HostPlatform by lazy {
            val system = System.getProperty("os.name").lowercase()
            val architecture = if (System.getProperty("os.arch") in setOf("aarch64", "arm64")) "ARM64" else "X64"
            val family = when {
                system.startsWith("windows") -> "WINDOWS"
                system.startsWith("mac") -> "MACOS"
                else -> "LINUX"
            }
            valueOf("${family}_$architecture")
        }
    }
}
