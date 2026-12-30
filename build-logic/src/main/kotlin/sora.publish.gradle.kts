import gg.sona.sora.gradle.PublicationSettings

plugins {
    `maven-publish`
}

val settings = PublicationSettings(providers, version.toString())

publishing {
    repositories {
        maven {
            name = "sona"
            url = uri(settings.repository)
            if (!settings.isDirectory) {
                credentials {
                    username = settings.username.orNull
                    password = settings.password.orNull
                }
            }
        }
    }
    publications.withType<MavenPublication>().configureEach {
        if (!name.endsWith("PluginMarkerMaven")) artifactId = "sora-${if (name.startsWith("distribution")) name else project.name}"
        settings.describe(this)
    }
}
