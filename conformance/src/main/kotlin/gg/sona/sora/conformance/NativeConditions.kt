package gg.sona.sora.conformance

class NativeConditions(private val optimizationMode: String) {
    private val properties = mapOf(
        "optimizationMode" to optimizationMode,
        "cacheMode" to "NO",
        "gcScheduler" to "ADAPTIVE",
        "target" to "mingw_x64",
        "targetFamily" to "MINGW",
        "targetArchitecture" to "X64",
        "isAppleTarget" to "false",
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
