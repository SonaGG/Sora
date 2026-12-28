import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.NativeBuildTask

plugins {
    base
}

val nativeBuild = tasks.register<NativeBuildTask>("nativeBuild") {
    sources.from(fileTree(layout.projectDirectory) {
        include("CMakeLists.txt", "include/**", "src/**")
    })
    sourceDirectory.set(layout.projectDirectory)
    llvmHome.set(
        providers.gradleProperty("sora.llvm.home").orElse(
            providers.systemProperty("user.home").map { "$it/.konan/dependencies/llvm-21-x86_64-windows-dev-150" },
        ),
    )
    visualStudioHome.set(
        providers.gradleProperty("sora.vs.home")
            .orElse("C:/Program Files/Microsoft Visual Studio/18/Community"),
    )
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
