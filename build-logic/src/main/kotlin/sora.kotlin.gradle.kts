import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.SoraToolchain

plugins {
    kotlin("jvm")
    id("sora.version")
}

kotlin {
    jvmToolchain(25)
    compilerOptions {
        allWarningsAsErrors.set(true)
        freeCompilerArgs.addAll("-Xno-param-assertions", "-Xno-call-assertions", "-Xno-receiver-assertions")
    }
}

dependencies {
    testImplementation(kotlin("test"))
}

tasks.test {
    useJUnitPlatform()
    jvmArgs("--enable-native-access=ALL-UNNAMED")
    jvmArgs(SoraToolchain(providers).properties())
}

val codeRules = tasks.register<CodeRulesTask>("codeRules") {
    sources.from(fileTree("src") { include("**/*.kt") })
    marker.set(layout.buildDirectory.file("code-rules.ok"))
}

tasks.check {
    dependsOn(codeRules)
}
