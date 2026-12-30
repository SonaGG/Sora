package gg.sona.sora.plugin

import org.gradle.api.GradleException
import org.gradle.api.Plugin
import org.gradle.api.initialization.Settings
import org.gradle.api.logging.Logging

class SoraPlugin : Plugin<Settings> {
    private val logger = Logging.getLogger(SoraPlugin::class.java)

    override fun apply(settings: Settings) {
        offerLibrary(settings, Release.bundled)
        val providers = settings.providers
        if (providers.gradleProperty(ENABLED).orNull == "false") return logger.lifecycle("Sora is off, because $ENABLED is false")
        if (providers.gradleProperty(NATIVE_HOME).isPresent) return logger.lifecycle("Sora: using the compiler that $NATIVE_HOME names")
        if (providers.gradleProperty(DATA_DIRECTORY).isPresent) {
            throw GradleException("Kotlin ignores Sora when $DATA_DIRECTORY is set. Remove it and set the environment variable KONAN_DATA_DIR instead")
        }
        val host = Host.current ?: return logger.warn("Sora has no version for this machine, so the stock compiler builds this project")
        val release = Release.bundled
        val directories = Directories.of(providers)
        settings.gradle.lifecycle.beforeProject { project ->
            val home = SoraHome(project, host, release, directories)
            project.extensions.extraProperties[NATIVE_HOME] = home
            project.plugins.withId(MULTIPLATFORM) {
                val path = home.toString()
                project.tasks.configureEach { if (StockWarning.appliesTo(it)) it.doFirst(StockWarning(path)) }
            }
        }
    }

    private fun offerLibrary(settings: Settings, release: Release) = settings.dependencyResolutionManagement.repositories.maven { repository ->
        repository.name = "sora"
        repository.setUrl(release.repository)
        repository.content { it.includeGroup("gg.sona") }
    }

    private companion object {
        const val ENABLED = "sora.enabled"
        const val MULTIPLATFORM = "org.jetbrains.kotlin.multiplatform"
        const val NATIVE_HOME = "kotlin.native.home"
        const val DATA_DIRECTORY = "konan.data.dir"
    }
}
