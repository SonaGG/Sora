package gg.sona.sora.plugin

import org.gradle.api.Project
import org.gradle.jvm.toolchain.JavaLanguageVersion
import org.gradle.jvm.toolchain.JavaToolchainService
import java.io.File
import java.io.RandomAccessFile

internal class SoraInstaller(private val project: Project, private val host: Host, private val release: Release, private val kotlin: String, private val directories: Directories) {
    private val home = directories.sora(release.version, kotlin)
    private val downloads = Downloads(project, host, release)
    private val installed = home.resolve(PROPERTIES)
    private val isInstalled: Boolean get() = installed.isFile

    fun install() {
        if (isInstalled) return
        synchronized(Release.bundled) {
            directories.installations.mkdirs()
            RandomAccessFile(directories.installations.resolve("install.lock"), "rw").use { file ->
                file.channel.lock().use { if (!isInstalled) installLocked() }
            }
        }
    }

    private fun installLocked() {
        val java = java()
        val stock = stock()
        project.logger.lifecycle("Installing Sora ${release.version} for Kotlin $kotlin")
        val directory = directories.installations.resolve("new-${release.version}")
        try {
            val archive = unpack(downloads.sora(), directory, installed)
            run(installed, java.path, "-Dsora.home=${archive.path}", "-cp", archive.resolve("server").path + "/*", LAUNCHER, "install", stock.path)
        } finally {
            directory.deleteRecursively()
        }
        check(isInstalled) { "Sora ${release.version} was not installed in $home" }
    }

    private fun stock(): File {
        val shared = directories.shared(host, kotlin)
        if (shared.resolve(PROVISIONED).isFile) return shared
        val own = directories.own(kotlin)
        if (own.isDirectory) return own
        project.logger.lifecycle("Downloading Kotlin/Native ${kotlin} for Sora")
        val directory = directories.installations.resolve("new-kotlin-${kotlin}")
        try {
            val unpacked = unpack(downloads.kotlin(kotlin), directory, own)
            check(unpacked.renameTo(own)) { "Could not move $unpacked to $own" }
        } finally {
            directory.deleteRecursively()
        }
        return own
    }

    private fun java(): File {
        project.pluginManager.apply("jvm-toolchains")
        val toolchains = project.extensions.getByType(JavaToolchainService::class.java)
        return toolchains.launcherFor { it.languageVersion.set(JavaLanguageVersion.of(JAVA_VERSION)) }.get().executablePath.asFile
    }

    private fun unpack(archive: File, directory: File, result: File): File {
        directory.deleteRecursively()
        directory.mkdirs()
        run(result, if (host.isWindows) "${System.getenv("SystemRoot")}\\System32\\tar.exe" else "tar", "-xf", archive.path, "-C", directory.path)
        return directory.listFiles().orEmpty().single(File::isDirectory)
    }

    private fun run(result: File, vararg command: String) {
        project.providers.of(InstallCommand::class.java) { source ->
            source.parameters.command.set(command.toList())
            source.parameters.result.set(result.path)
        }.get()
    }

    private companion object {
        const val PROPERTIES = "konan/sora/sora.properties"
        const val PROVISIONED = "provisioned.ok"
        const val LAUNCHER = "gg.sona.sora.server.Launcher"
        const val JAVA_VERSION = 25
    }
}
