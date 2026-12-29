package gg.sona.sora.conformance

import gg.sona.sora.codegen.Target

class NativeConditions(private val optimizationMode: String) {
    private val isApple = Target.host.name.startsWith("MACOS")
    private val properties = mapOf(
        "optimizationMode" to optimizationMode,
        "cacheMode" to "NO",
        "gcScheduler" to "ADAPTIVE",
        "target" to Target.host.klibName,
        "targetFamily" to if (Target.host.isWindows) "MINGW" else if (isApple) "OSX" else "LINUX",
        "targetArchitecture" to if (Target.host.klibName.endsWith("arm64")) "ARM64" else "X64",
        "isAppleTarget" to isApple.toString(),
        "targetSupportsCoreSymbolication" to "false",
    )

    fun matches(directives: Directives, name: String): Boolean {
        if (name !in directives) return false
        val conditions = directives.lines(name)
        return conditions.isEmpty() || conditions.any { condition -> condition.split("&&").all(::holds) }
    }

    private fun holds(condition: String): Boolean {
        val (property, value) = condition.split('=', limit = 2).map(String::trim)
        return properties[property] == value
    }
}
