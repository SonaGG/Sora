package gg.sona.sora.gradle

import org.gradle.api.provider.Provider
import org.gradle.api.provider.ProviderFactory
import org.gradle.api.publish.maven.MavenPublication

class PublicationSettings(providers: ProviderFactory) {
    private val licenseName = providers.gradleProperty("sora.license.name").getOrElse("")
    private val licenseUrl = providers.gradleProperty("sora.license.url").getOrElse("")

    val signingKey: Provider<String> = providers.environmentVariable("SIGNING_KEY").filter(String::isNotBlank)
    val signingPassword: Provider<String> = providers.environmentVariable("SIGNING_PASSWORD")
    val hasLicense: Boolean = licenseName.isNotBlank() && licenseUrl.isNotBlank()

    fun describe(publication: MavenPublication) = publication.pom {
        name.set(publication.artifactId)
        description.set("Sora, a compiler, garbage collector and runtime for Kotlin/Native")
        url.set(REPOSITORY)
        if (hasLicense) {
            licenses {
                license {
                    name.set(licenseName)
                    url.set(licenseUrl)
                }
            }
        }
        developers {
            developer {
                id.set("SonaGG")
                organization.set("Sona")
                organizationUrl.set("https://github.com/SonaGG")
            }
        }
        scm {
            url.set(REPOSITORY)
            connection.set("scm:git:$REPOSITORY.git")
        }
    }

    private companion object {
        const val REPOSITORY = "https://github.com/SonaGG/Sora"
    }
}
