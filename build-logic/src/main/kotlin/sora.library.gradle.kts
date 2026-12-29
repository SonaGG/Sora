plugins {
    id("sora.kotlin")
    id("sora.publish")
}

java {
    withSourcesJar()
    withJavadocJar()
}

publishing.publications.register<MavenPublication>("library") {
    from(components["java"])
    suppressAllPomMetadataWarnings()
}
