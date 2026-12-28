package gg.sona.sora.gradle

import org.gradle.api.DefaultTask
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.provider.Property
import org.gradle.api.tasks.Classpath
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import org.gradle.work.DisableCachingByDefault
import java.io.File
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.security.MessageDigest

@DisableCachingByDefault(because = "The distribution links to files on this machine")
abstract class DistributionTask : DefaultTask() {
    @get:Input
    abstract val stock: Property<String>

    @get:Input
    abstract val dependencies: Property<String>

    @get:Input
    abstract val javaHome: Property<String>

    @get:Classpath
    abstract val clientJars: ConfigurableFileCollection

    @get:Classpath
    abstract val serverJars: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val driverDirectory: ConfigurableFileCollection

    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val runtimeDirectory: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun assemble() {
        val version = fingerprint(clientJars.files + serverJars.files + driverDirectory.asFileTree.files + runtimeDirectory.asFileTree.files)
        val home = outputDirectory.get().asFile.resolve(version)
        outputDirectory.get().asFile.resolve("latest.txt").writeText(home.path)
        if (home.resolve("konan/sora/sora.properties").isFile) return
        val stockHome = File(stock.get())
        check(stockHome.resolve(COMPILER).isFile) { "$stockHome is not a Kotlin/Native home" }
        mirror(stockHome.toPath(), home.toPath())
        val sora = home.resolve("konan/sora")
        clientJars.forEach { copy(it, if (it.name == home.resolve(COMPILER).name) home.resolve(COMPILER) else sora.resolve("client/${stable(it)}")) }
        serverJars.forEach { copy(it, sora.resolve("server/${it.name}")) }
        copyFiles(driverDirectory, sora.resolve("native"))
        copyFiles(runtimeDirectory, sora.resolve("runtime"))
        val properties = mapOf(
            "version" to version,
            "java.home" to javaHome.get(),
            "stock.home" to stock.get(),
            "dependencies" to dependencies.get(),
        )
        sora.resolve("sora.properties").writeText(properties.entries.joinToString("\n", postfix = "\n") { (name, value) -> "$name=${value.replace('\\', '/')}" })
    }

    private fun mirror(source: Path, target: Path) {
        Files.walkFileTree(source, object : SimpleFileVisitor<Path>() {
            override fun preVisitDirectory(directory: Path, attributes: BasicFileAttributes): FileVisitResult {
                Files.createDirectories(target.resolve(source.relativize(directory).toString()))
                return FileVisitResult.CONTINUE
            }

            override fun visitFile(file: Path, attributes: BasicFileAttributes): FileVisitResult {
                val name = source.relativize(file).toString().replace('\\', '/')
                val link = target.resolve(name)
                if (name != COMPILER && name != ".lock" && !Files.exists(link)) Files.createLink(link, file)
                return FileVisitResult.CONTINUE
            }
        })
    }

    private fun stable(file: File): String = if (file.name.startsWith("kotlin-stdlib")) "kotlin-stdlib.jar" else file.name

    private fun copyFiles(directories: ConfigurableFileCollection, target: File) =
        directories.forEach { directory -> directory.walkTopDown().filter(File::isFile).forEach { copy(it, target.resolve(it.relativeTo(directory).path)) } }

    private fun copy(source: File, target: File) {
        target.parentFile.mkdirs()
        source.copyTo(target, overwrite = true)
    }

    private fun fingerprint(files: Collection<File>): String {
        val digest = MessageDigest.getInstance("SHA-256")
        files.sortedBy(File::getName).forEach { digest.update(it.readBytes()) }
        return digest.digest().take(8).joinToString("") { "%02x".format(it) }
    }

    private companion object {
        const val COMPILER = "konan/lib/kotlin-native-compiler-embeddable.jar"
    }
}
