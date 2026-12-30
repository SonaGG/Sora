package gg.sona.sora.gradle

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.publish.maven.MavenPublication

class PublicationSettings(providers: ProviderFactory, version: String) {
    private val server = providers.gradleProperty("sora.maven.url").get()

    val repository: String = "$server/${if (version.endsWith("-SNAPSHOT")) "snapshots" else "releases"}"
    val isDirectory: Boolean = server.startsWith("file:")
    val username: Provider<String> = providers.environmentVariable("MAVEN_USERNAME")
    val password: Provider<String> = providers.environmentVariable("MAVEN_PASSWORD")

    fun describe(publication: MavenPublication) = publication.pom {
        name.set(publication.artifactId)
        description.set("Sora, a compiler, garbage collector and runtime for Kotlin/Native")
        url.set(SOURCES)
        licenses {
            license {
                name.set("PolyForm Noncommercial License 1.0.0")
                url.set("https://polyformproject.org/licenses/noncommercial/1.0.0")
            }
        }
        organization {
            name.set("Sona Interactive, Inc.")
            url.set("https://github.com/SonaGG")
        }
        scm {
            url.set(SOURCES)
            connection.set("scm:git:$SOURCES.git")
        }
    }

    private companion object {
        const val SOURCES = "https://github.com/SonaGG/Sora"
    }
}
