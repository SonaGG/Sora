package gg.sona.sora.compiler

import java.util.Properties

object SoraVersion {
    val name: String by lazy {
        val properties = Properties()
        checkNotNull(SoraVersion::class.java.getResourceAsStream("/sora.properties")).use(properties::load)
        properties.getProperty("version")
    }
}
