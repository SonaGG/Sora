import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.dsl.KotlinVersion

plugins {
    id("sora.kotlin")
    id("sora.publish")
    `java-gradle-plugin`
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_17
        languageVersion = KotlinVersion.KOTLIN_2_3
        apiVersion = KotlinVersion.KOTLIN_2_3
        freeCompilerArgs.addAll("-Xjdk-release=17", "-Xsuppress-version-warnings")
    }
}

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

configurations.implementation { withDependencies { removeIf { it.name == "kotlin-stdlib" } } }

dependencies {
    compileOnly(kotlin("stdlib"))
}

gradlePlugin {
    plugins.create("sora") {
        id = "gg.sona.sora"
        implementationClass = "gg.sona.sora.plugin.SoraPlugin"
        displayName = "Sora"
        description = "Compiles Kotlin/Native projects with Sora"
    }
}

tasks.processResources {
    val values = mapOf("version" to version.toString(), "kotlin" to providers.gradleProperty("sora.kotlin.versions").get(), "server" to providers.gradleProperty("sora.maven.url").get())
    inputs.properties(values)
    filesMatching("**/sora.properties") { expand(values) }
}
