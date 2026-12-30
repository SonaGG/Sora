package gg.sona.sora.plugin

import org.gradle.api.Project
import java.io.File

internal class Downloads(project: Project, private val host: Host, private val release: Release) {
    private val script = project.buildscript

    fun sora(): File {
        script.repositories.maven { repository ->
            repository.name = "sora"
            repository.setUrl(release.repository)
            repository.mavenContent { it.includeModule(GROUP, host.artifact) }
        }
        return file("$GROUP:${host.artifact}:${release.version}:${host.sora}@${host.archive}")
    }

    fun kotlin(version: String): File {
        script.repositories.mavenCentral { repository -> repository.mavenContent { it.includeModule(KOTLIN_GROUP, KOTLIN_MODULE) } }
        return file("$KOTLIN_GROUP:$KOTLIN_MODULE:${version}:${host.kotlin}@${host.archive}")
    }

    private fun file(notation: String): File {
        val configuration = script.configurations.detachedConfiguration(script.dependencies.create(notation))
        configuration.isTransitive = false
        return configuration.singleFile
    }

    private companion object {
        const val GROUP = "gg.sona"
        const val KOTLIN_GROUP = "org.jetbrains.kotlin"
        const val KOTLIN_MODULE = "kotlin-native-prebuilt"
    }
}
