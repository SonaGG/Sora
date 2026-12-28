import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.RuntimeBuildTask
import gg.sona.sora.gradle.RuntimeTestTask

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

val runtimeTestBuild = tasks.register<RuntimeBuildTask>("runtimeTestBuild") {
    sources.from(fileTree(layout.projectDirectory.dir("test")))
    sources.from(fileTree(layout.projectDirectory.dir("src")) { include("*.h") })
    llvmHome.set(runtimeBuild.flatMap { it.llvmHome })
    sysroot.set(runtimeBuild.flatMap { it.sysroot })
    triple.set(runtimeBuild.flatMap { it.triple })
    flags.set(runtimeBuild.flatMap { it.flags }.map { it + "-fno-builtin" })
    outputDirectory.set(layout.buildDirectory.dir("windows-x64-test"))
}

val runtimeTest = tasks.register<RuntimeTestTask>("runtimeTest") {
    tests.from(runtimeTestBuild)
    runtime.from(runtimeBuild)
    llvmHome.set(runtimeBuild.flatMap { it.llvmHome })
    sysroot.set(runtimeBuild.flatMap { it.sysroot })
    executable.set(layout.buildDirectory.file("runtime-test.exe"))
}

tasks.assemble {
    dependsOn(runtimeBuild)
}

tasks.check {
    dependsOn(codeRules, runtimeTest)
}

configurations.consumable("nativeLibrary") {
    outgoing.artifact(runtimeBuild.flatMap { it.outputDirectory })
}
