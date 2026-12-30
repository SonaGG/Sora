import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    kotlin("multiplatform") version "2.4.21"
    `maven-publish`
}

group = "gg.sona"
version = providers.gradleProperty("sora.version").get()

kotlin {
    explicitApi()
    jvmToolchain(25)
    coreLibrariesVersion = "2.4.0"
    compilerOptions { allWarningsAsErrors = true }

    jvm {
        compilerOptions {
            jvmTarget = JvmTarget.JVM_11
            freeCompilerArgs.add("-Xjdk-release=11")
        }
    }
    mingwX64()
    linuxX64()
    linuxArm64()
    macosArm64()
    @Suppress("DEPRECATION") macosX64()
    iosArm64()
    iosSimulatorArm64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        val unixMain = create("unixMain") { dependsOn(nativeMain.get()) }
        linuxMain.get().dependsOn(unixMain)
        appleMain.get().dependsOn(unixMain)
        commonTest.dependencies {
            implementation(kotlin("test"))
        }
    }
}

val server = providers.gradleProperty("sora.maven.url").get()

publishing {
    repositories.maven("$server/${if (version.toString().endsWith("-SNAPSHOT")) "snapshots" else "releases"}") {
        name = "sona"
        if (!server.startsWith("file:")) {
            credentials {
                username = providers.environmentVariable("MAVEN_USERNAME").orNull
                password = providers.environmentVariable("MAVEN_PASSWORD").orNull
            }
        }
    }
    publications.withType<MavenPublication>().configureEach {
        pom {
            name = "sora-library"
            description = "The library of Sora, a compiler, garbage collector and runtime for Kotlin/Native"
            url = "https://github.com/SonaGG/Sora"
            licenses {
                license {
                    name = "PolyForm Noncommercial License 1.0.0"
                    url = "https://polyformproject.org/licenses/noncommercial/1.0.0"
                }
            }
            organization {
                name = "Sona Interactive, Inc."
                url = "https://github.com/SonaGG"
            }
            scm {
                url = "https://github.com/SonaGG/Sora"
                connection = "scm:git:https://github.com/SonaGG/Sora.git"
            }
        }
    }
}
