plugins {
    id("sora.kotlin")
}

tasks.jar {
    from(configurations.runtimeClasspath.map { files -> files.map(::zipTree) })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    manifest { attributes("Main-Class" to "gg.sona.sora.programs.MainKt") }
}
