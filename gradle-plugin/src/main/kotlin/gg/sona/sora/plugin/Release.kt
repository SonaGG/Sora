package gg.sona.sora.plugin

import java.util.Properties

internal class Release(val version: String, private val supported: List<String>, server: String) {
    val repository: String = "$server/${if (version.endsWith("-SNAPSHOT")) "snapshots" else "releases"}"

    fun kotlinFor(used: String?): String {
        if (used == null) return supported.last()
        return supported.lastOrNull { compareValuesBy(minor(it), minor(used), { it.first }, { it.second }) <= 0 } ?: supported.first()
    }

    private fun minor(version: String): Pair<Int, Int> {
        val (major, minor) = version.split('.', '-').mapNotNull(String::toIntOrNull) + listOf(0, 0)
        return major to minor
    }

    companion object {
        val bundled: Release by lazy {
            val properties = Properties()
            checkNotNull(Release::class.java.getResourceAsStream("sora.properties")).use(properties::load)
            Release(properties.getProperty("version"), properties.getProperty("kotlin").split(','), properties.getProperty("server"))
        }
    }
}
