package gg.sona.sora.server

import gg.sona.sora.codegen.Target
import gg.sona.sora.compiler.SoraVersion
import java.io.IOException
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption
import kotlin.io.path.createDirectories
import kotlin.io.path.isRegularFile
import kotlin.io.path.name
import kotlin.io.path.writeText

class Installer(private val home: Path, private val stock: Path) {
    fun install(): Path {
        check(stock.resolve(COMPILER).isRegularFile()) {
            "$stock is not a Kotlin/Native home. Build a Kotlin/Native project with Kotlin $KOTLIN_VERSION once, or pass the home as an argument"
        }
        check(!stock.resolve(PROPERTIES).isRegularFile()) { "$stock already contains Sora. Pass the home of the stock compiler" }
        val target = dataDirectory.resolve("sora/${SoraVersion.name}-kotlin-${stock.name.substringAfterLast('-')}")
        target.toFile().deleteRecursively()
        copy(stock, target, linked = true)
        for (part in listOf("client", "server", "native", "runtime")) copy(home.resolve(part), target.resolve("konan/sora/$part"), linked = false)
        Files.move(target.resolve("konan/sora/client/${COMPILER.substringAfterLast('/')}"), target.resolve(COMPILER), StandardCopyOption.REPLACE_EXISTING)
        target.resolve(PROPERTIES).writeText(properties())
        return target
    }

    private fun properties(): String = mapOf(
        "version" to SoraVersion.name,
        "java.home" to System.getProperty("java.home"),
        "stock.home" to stock.toString(),
        "dependencies" to dataDirectory.resolve("dependencies").toString(),
    ).entries.joinToString("\n", postfix = "\n") { (name, value) -> "$name=${value.replace('\\', '/')}" }

    private fun copy(source: Path, target: Path, linked: Boolean) = Files.walk(source).use { files ->
        for (file in files) {
            val copied = target.resolve(source.relativize(file).toString())
            when {
                Files.isDirectory(file) -> copied.createDirectories()
                file == stock.resolve(COMPILER) || !linked || !link(file, copied) -> Files.copy(file, copied, StandardCopyOption.COPY_ATTRIBUTES)
            }
        }
    }

    private fun link(file: Path, copied: Path): Boolean = try {
        Files.createLink(copied, file)
        true
    } catch (_: IOException) {
        false
    } catch (_: UnsupportedOperationException) {
        false
    }

    companion object {
        const val KOTLIN_VERSION = "2.5.0"
        private const val COMPILER = "konan/lib/kotlin-native-compiler-embeddable.jar"
        private const val PROPERTIES = "konan/sora/sora.properties"

        val dataDirectory: Path get() = System.getenv("KONAN_DATA_DIR")?.let(Path::of) ?: Path.of(System.getProperty("user.home"), ".konan")

        val defaultStock: Path
            get() {
                val architecture = if (Target.host == Target.MACOS_ARM64) "aarch64" else "x86_64"
                val system = Target.host.name.substringBefore('_').lowercase()
                return dataDirectory.resolve("kotlin-native-prebuilt-$system-$architecture-$KOTLIN_VERSION")
            }
    }
}
