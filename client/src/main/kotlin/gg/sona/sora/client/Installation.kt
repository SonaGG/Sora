package gg.sona.sora.client

import java.io.File
import java.util.Properties

class Installation(val home: File) {
    private val properties = Properties().apply { directory.resolve("sora.properties").inputStream().use(::load) }

    val directory: File get() = home.resolve("konan/sora")

    val stockJar: File get() = File(required("stock.home")).resolve("konan/lib/kotlin-native-compiler-embeddable.jar")

    val version: String get() = required("version")

    val java: File get() = File(required("java.home")).resolve(if (File.separatorChar == '\\') "bin/java.exe" else "bin/java")

    val dependencies: String get() = required("dependencies")

    private fun required(name: String): String = checkNotNull(properties.getProperty(name)) { "$name is missing in $directory/sora.properties" }

    companion object {
        fun locate(): Installation {
            val jar = File(Installation::class.java.protectionDomain.codeSource.location.toURI())
            return Installation(jar.parentFile.parentFile.parentFile)
        }
    }
}
