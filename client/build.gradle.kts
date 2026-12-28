import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("sora.kotlin")
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_1_8
        freeCompilerArgs.add("-Xjdk-release=1.8")
        freeCompilerArgs.add("-Xsuppress-version-warnings")
    }
}

java {
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.jar {
    archiveFileName = "kotlin-native-compiler-embeddable.jar"
    manifest { attributes("Class-Path" to "../sora/client/kotlin-stdlib.jar", "Main-Class" to "org.jetbrains.kotlin.cli.utilities.MainKt") }
}
