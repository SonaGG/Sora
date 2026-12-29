package gg.sona.sora.client

object HostTarget {
    val name: String by lazy {
        val system = System.getProperty("os.name").lowercase()
        val architecture = if (System.getProperty("os.arch") in setOf("aarch64", "arm64")) "arm64" else "x64"
        when {
            system.startsWith("windows") -> "mingw_x64"
            system.startsWith("mac") -> "macos_$architecture"
            else -> "linux_$architecture"
        }
    }
}
