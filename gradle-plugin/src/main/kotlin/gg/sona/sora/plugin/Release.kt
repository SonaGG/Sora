package gg.sona.sora.plugin

import java.util.Properties

internal class Release(val version: String, val kotlin: String, server: String) {
    val repository: String = "$server/${if (version.endsWith("-SNAPSHOT")) "snapshots" else "releases"}"

    companion object {
        val bundled: Release by lazy {
            val properties = Properties()
            checkNotNull(Release::class.java.getResourceAsStream("sora.properties")).use(properties::load)
            Release(properties.getProperty("version"), properties.getProperty("kotlin"), properties.getProperty("server"))
        }
    }
}
