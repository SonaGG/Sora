import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.HostPlatform
import gg.sona.sora.gradle.NativeBuildTask
import gg.sona.sora.gradle.SoraToolchain

plugins {
    base
}

val toolchain = SoraToolchain(providers)

tasks.withType<NativeBuildTask>().configureEach {
    sources.from(fileTree(layout.projectDirectory) {
        include("CMakeLists.txt", "include/**", "src/**")
    })
    sourceDirectory.set(layout.projectDirectory)
    compilerHome.set(toolchain.llvm)
    keepsSymbols.set(providers.gradleProperty("sora.symbols").map(String::toBoolean).orElse(false))
    visualStudioHome.set(providers.gradleProperty("sora.vs.home"))
    if (!toolchain.host.isWindows) compilerFlags.set(toolchain.compilerFlags(toolchain.host.runtime))
}

val nativeBuild = tasks.register<NativeBuildTask>("nativeBuild") {
    llvmHome.set(toolchain.llvm)
    if (toolchain.host.isMac) macArchitecture.set(toolchain.host.macArchitecture)
    outputDirectory.set(layout.buildDirectory.dir("native"))
}

if (toolchain.host == HostPlatform.MACOS_ARM64) {
    tasks.register<NativeBuildTask>("nativeBuildMacosX64") {
        llvmHome.set(toolchain.dependencies.map { "$it/${HostPlatform.MACOS_X64.llvm}" })
        macArchitecture.set(HostPlatform.MACOS_X64.macArchitecture)
        outputDirectory.set(layout.buildDirectory.dir("native-macos-x64"))
    }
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
