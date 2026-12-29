import gg.sona.sora.gradle.PublicationSettings

plugins {
    `maven-publish`
    signing
}

val settings = PublicationSettings(providers)

publishing {
    repositories {
        maven {
            name = "staging"
            url = uri(rootProject.layout.buildDirectory.dir("staging"))
        }
    }
    publications.withType<MavenPublication>().configureEach {
        artifactId = "sora-${if (name == "distribution") name else project.name}"
        settings.describe(this)
    }
}

signing {
    val key = settings.signingKey.orNull
    if (key != null) {
        useInMemoryPgpKeys(key, settings.signingPassword.orNull)
        sign(publishing.publications)
    }
}

tasks.withType<PublishToMavenRepository>().configureEach {
    val hasLicense = settings.hasLicense
    doFirst { check(hasLicense) { "Set sora.license.name and sora.license.url before publishing to Maven Central" } }
}
