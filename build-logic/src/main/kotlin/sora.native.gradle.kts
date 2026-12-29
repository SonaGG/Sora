import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.NativeBuildTask
import gg.sona.sora.gradle.SoraToolchain

plugins {
    base
}

val toolchain = SoraToolchain(providers)

val nativeBuild = tasks.register<NativeBuildTask>("nativeBuild") {
    sources.from(fileTree(layout.projectDirectory) {
        include("CMakeLists.txt", "include/**", "src/**")
    })
    sourceDirectory.set(layout.projectDirectory)
    llvmHome.set(toolchain.llvm)
    visualStudioHome.set(providers.gradleProperty("sora.vs.home"))
    if (toolchain.host.isLinux) compilerFlags.set(toolchain.dependencies.map(toolchain.host.runtime::toolchainFlags))
    outputDirectory.set(layout.buildDirectory.dir("native"))
}

val codeRules = tasks.register<CodeRulesTask>("codeRules") {
    sources.from(fileTree(layout.projectDirectory) { include("include/**", "src/**") })
    marker.set(layout.buildDirectory.file("code-rules.ok"))
}

tasks.assemble {
    dependsOn(nativeBuild)
}

tasks.check {
    dependsOn(codeRules)
}

configurations.consumable("nativeLibrary") {
    outgoing.artifact(nativeBuild.flatMap { it.outputDirectory })
}
