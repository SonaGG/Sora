package gg.sona.sora.plugin

import org.gradle.api.Project
import java.util.Properties

internal class SoraHome(private val project: Project, private val host: Host, private val release: Release, private val directories: Directories) {
    private val path: String by lazy {
        val kotlin = release.kotlinFor(usedKotlin(), host)
        SoraInstaller(project, host, release, kotlin, directories).install()
        directories.sora(release.version, kotlin).path
    }

    override fun toString(): String = path

    private fun usedKotlin(): String? {
        val resource = project.buildscript.classLoader.getResources(RESOURCE).asSequence().firstOrNull { "kotlin-gradle-plugin" in it.path } ?: return null
        return resource.openStream().use { Properties().apply { load(it) } }.getProperty("project.version")
    }

    private companion object {
        const val RESOURCE = "project.properties"
    }
}
