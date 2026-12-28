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

rootProject.name = "flint"

include(":mir", ":codegen", ":native:llvm", ":bench", ":klib", ":link", ":native:runtime")
