package gg.sona.sora.gradle

import java.io.File

class HostFiles(private val root: File) {
    val names: List<String> = root.listFiles().orEmpty().filter(File::isDirectory).map { it.name.removePrefix(PREFIX) }.sorted()

    fun driver(host: String): File = root.resolve("$PREFIX$host/llvm/build/native")

    fun libraries(host: String): File = root.resolve("$PREFIX$host/runtime/build/libraries")

    private companion object {
        const val PREFIX = "host-"
    }
}
