import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.RuntimeBuildTask

plugins {
    base
}

val dependencies = providers.systemProperty("user.home").map { "$it/.konan/dependencies" }

val runtimeBuild = tasks.register<RuntimeBuildTask>("runtimeBuild") {
    sources.from(fileTree(layout.projectDirectory.dir("src")))
    llvmHome.set(dependencies.map { "$it/llvm-21-x86_64-windows-dev-150" })
    sysroot.set(dependencies.map { "$it/msys2-mingw-w64-x86_64-2" })
    triple.set("x86_64-w64-mingw32")
    flags.set(
        listOf(
            "-std=c++20", "-Os", "-Wall", "-Wextra", "-Werror", "-fno-exceptions", "-fno-rtti", "-fno-stack-protector",
            "-ffunction-sections", "-fdata-sections", "-fno-emulated-tls", "-ftls-model=local-exec",
        ),
    )
    outputDirectory.set(layout.buildDirectory.dir("windows-x64"))
}

val codeRules = tasks.register<CodeRulesTask>("codeRules") {
    sources.from(fileTree(layout.projectDirectory.dir("src")))
    marker.set(layout.buildDirectory.file("code-rules.ok"))
}

tasks.assemble {
    dependsOn(runtimeBuild)
}

tasks.check {
    dependsOn(codeRules)
}

configurations.consumable("nativeLibrary") {
    outgoing.artifact(runtimeBuild.flatMap { it.outputDirectory })
}
