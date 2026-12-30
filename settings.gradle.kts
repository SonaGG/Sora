pluginManagement {
    includeBuild("build-logic")
}

plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "sora"

include(":mir", ":codegen", ":native:llvm", ":bench", ":bench:programs", ":bench:games", ":klib", ":link", ":lower", ":interop", ":compiler", ":native:runtime", ":conformance", ":fuzz", ":client", ":server", ":gradle-plugin")
