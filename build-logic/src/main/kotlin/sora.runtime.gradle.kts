import gg.sona.sora.gradle.CodeRulesTask
import gg.sona.sora.gradle.RuntimeBuildTask
import gg.sona.sora.gradle.RuntimePlatform
import gg.sona.sora.gradle.RuntimeTestTask
import gg.sona.sora.gradle.SoraToolchain

plugins {
    base
}

val toolchain = SoraToolchain(providers)
val dependencies = toolchain.dependencies
val compiler = toolchain.llvm

val collectorSources = listOf("CollectionCycle", "Marker", "MarkWorker", "Nursery", "PinTable", "ScheduledCollection", "StackMap", "StackWalker", "TraceQueue", "Tracer", "Tracing").map { "$it.cpp" }

fun sourcesFor(platform: RuntimePlatform, directory: String): FileTree = fileTree(layout.projectDirectory.dir(directory)) {
    include("*")
    platform.sources.forEach { include("$it/*") }
}

val libraries = tasks.register<Sync>("runtimeLibraries") {
    into(layout.buildDirectory.dir("libraries"))
}

val codeRules = tasks.register<CodeRulesTask>("codeRules") {
    sources.from(fileTree(layout.projectDirectory.dir("src")), fileTree(layout.projectDirectory.dir("manual")))
    marker.set(layout.buildDirectory.file("code-rules.ok"))
}

tasks.check {
    dependsOn(codeRules)
}

for (platform in toolchain.targets.get()) {
    val suffix = platform.taskSuffix
    val platformFlags = dependencies.map(platform::compilerFlags)
    val platformSysroot = toolchain.sysroot(platform)

    val runtimeBuild = tasks.register<RuntimeBuildTask>("runtimeBuild$suffix") {
        sources.from(sourcesFor(platform, "src"))
        llvmHome.set(compiler)
        sysroot.set(platformSysroot)
        triple.set(platform.triple)
        flags.set(platformFlags)
        outputDirectory.set(layout.buildDirectory.dir(platform.directory))
    }

    val manualBuild = tasks.register<RuntimeBuildTask>("runtimeManualBuild$suffix") {
        val replacements = fileTree(layout.projectDirectory.dir("manual"))
        val replaced = replacements.files.map { it.name }.toSet() + collectorSources
        sources.from(sourcesFor(platform, "src").matching { exclude { it.name in replaced } })
        sources.from(replacements)
        llvmHome.set(compiler)
        sysroot.set(platformSysroot)
        triple.set(platform.triple)
        flags.set(platformFlags)
        outputDirectory.set(layout.buildDirectory.dir("${platform.directory}-manual"))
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
        linuxDistribution.set(toolchain.linuxDistribution)
        executable.set(layout.buildDirectory.file("runtime-test-${platform.directory}${if (platform.isWindows) ".exe" else ""}"))
    }

    libraries.configure {
        into(platform.directory) {
            from(runtimeBuild)
            into("manual") { from(manualBuild) }
        }
    }
    tasks.check { dependsOn(runtimeTest) }
}

tasks.assemble {
    dependsOn(libraries)
}

configurations.consumable("nativeLibrary") {
    outgoing.artifact(layout.buildDirectory.dir("libraries")) { builtBy(libraries) }
}
