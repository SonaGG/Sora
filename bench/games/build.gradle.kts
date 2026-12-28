plugins {
    id("sora.kotlin")
}

sourceSets.main {
    kotlin.srcDirs("src/common", "src/world", "src/raycaster", "src/programs", "src/jvm")
}

tasks.jar {
    from(configurations.runtimeClasspath.map { files -> files.map(::zipTree) })
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
