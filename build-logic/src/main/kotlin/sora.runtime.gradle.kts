import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.RuntimeBuildTask
import gg.sona.sora.gradle.RuntimePlatform
import gg.sona.sora.gradle.RuntimeTestTask

plugins {
    base
}

val dependencies = providers.systemProperty("user.home").map { "$it/.konan/dependencies" }
val compiler = dependencies.map { "$it/llvm-21-x86_64-windows-dev-150" }
val distribution = providers.gradleProperty("sora.wsl.distribution").orElse("Ubuntu")

fun sourcesFor(platform: RuntimePlatform, directory: String): FileTree = fileTree(layout.projectDirectory.dir(directory)) {
    include("*")
    platform.sources.forEach { include("$it/*") }
}

val libraries = tasks.register<Sync>("runtimeLibraries") {
    into(layout.buildDirectory.dir("libraries"))
}

val codeRules = tasks.register<CodeRulesTask>("codeRules") {
    sources.from(fileTree(layout.projectDirectory.dir("src")))
    marker.set(layout.buildDirectory.file("code-rules.ok"))
}

tasks.check {
    dependsOn(codeRules)
}

for (platform in RuntimePlatform.entries) {
    val suffix = platform.taskSuffix
    val platformFlags = dependencies.map(platform::compilerFlags)
    val platformSysroot = dependencies.map { "$it/${platform.sysroot}" }

    val runtimeBuild = tasks.register<RuntimeBuildTask>("runtimeBuild$suffix") {
        sources.from(sourcesFor(platform, "src"))
        llvmHome.set(compiler)
        sysroot.set(platformSysroot)
        triple.set(platform.triple)
        flags.set(platformFlags)
        outputDirectory.set(layout.buildDirectory.dir(platform.directory))
    }

    val runtimeTestBuild = tasks.register<RuntimeBuildTask>("runtimeTestBuild$suffix") {
        sources.from(sourcesFor(platform, "test"))
        sources.from(sourcesFor(platform, "src").matching { include("**/*.h") })
        llvmHome.set(compiler)
        sysroot.set(platformSysroot)
        triple.set(platform.triple)
        flags.addAll(platformFlags)
        flags.add("-fno-builtin")
        outputDirectory.set(layout.buildDirectory.dir("${platform.directory}-test"))
    }

    val runtimeTest = tasks.register<RuntimeTestTask>("runtimeTest$suffix") {
        this.platform.set(platform)
        tests.from(runtimeTestBuild)
        runtime.from(runtimeBuild)
        llvmHome.set(compiler)
        sysroot.set(platformSysroot)
        linuxDistribution.set(distribution)
        executable.set(layout.buildDirectory.file("runtime-test-${platform.directory}${if (platform.isLinux) "" else ".exe"}"))
    }

    libraries.configure { into(platform.directory) { from(runtimeBuild) } }
    tasks.check { dependsOn(runtimeTest) }
}

tasks.assemble {
    dependsOn(libraries)
}

configurations.consumable("nativeLibrary") {
    outgoing.artifact(layout.buildDirectory.dir("libraries")) { builtBy(libraries) }
}
