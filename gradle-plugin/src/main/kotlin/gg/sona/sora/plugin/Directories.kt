package gg.sona.sora.plugin

import org.gradle.api.provider.ProviderFactory
import java.io.File

internal class Directories(private val root: File) {
    val installations: File get() = root.resolve("sora")

    fun sora(version: String, kotlin: String): File = installations.resolve("$version-kotlin-$kotlin")

    fun shared(host: Host, kotlin: String): File = root.resolve("kotlin-native-prebuilt-${host.kotlin}-$kotlin")

    fun own(kotlin: String): File = installations.resolve("kotlin-$kotlin")

    companion object {
        fun of(providers: ProviderFactory): Directories {
            val chosen = providers.environmentVariable("KONAN_DATA_DIR").orNull?.let(::File)
            return Directories(chosen ?: File(providers.systemProperty("user.home").get(), ".konan"))
        }
    }
}
