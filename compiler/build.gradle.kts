import gg.sona.sora.gradle.SoraToolchain
import gg.sona.sora.gradle.TestInteropTask
import gg.sona.sora.gradle.TestProgramsTask

plugins {
    id("sora.library")
    application
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }

dependencies {
    api(project(":lower"))
    api(project(":link"))
    api(project(":interop"))
    testImplementation(testFixtures(project(":link")))
    testImplementation("org.junit.platform:junit-platform-launcher:1.10.1")
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
}

val toolchain = SoraToolchain(providers)
val kotlinNative = toolchain.kotlinNative

val testInterop = tasks.register<Sync>("testInterop") { into(layout.buildDirectory.dir("test-interop")) }
val testPrograms = tasks.register<Sync>("testPrograms") { into(layout.buildDirectory.dir("test-programs")) }
val testEdits = tasks.register<Sync>("testEdits") { into(layout.buildDirectory.dir("test-edits")) }

for (platform in toolchain.targets.get()) {
    val suffix = platform.taskSuffix

    val interop = tasks.register<TestInteropTask>("testInterop$suffix") {
        sources.set(layout.projectDirectory.dir("src/test/interop"))
        llvmHome.set(toolchain.llvm)
        kotlinNativeHome.set(kotlinNative)
        compilerFlags.set(toolchain.compilerFlags(platform))
        this.platform.set(platform)
        outputDirectory.set(layout.buildDirectory.dir("interop/${platform.directory}"))
    }

    val interopKlibs = toolchain.interopKlibs.orNull?.let { fileTree(layout.settingsDirectory.dir("$it/${platform.klibName}")) } ?: files(interop).asFileTree

    val programs = tasks.register<TestProgramsTask>("testPrograms$suffix") {
        sources.from(fileTree("src/test/programs") { exclude(listOf("windows", "linux", "macos").filter { !platform.directory.startsWith(it) }.map { "$it/**" }) })
        libraries.from(interopKlibs.matching { include("*.klib") })
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        outputDirectory.set(layout.buildDirectory.dir("programs/${platform.directory}"))
    }

    val olderPrograms = tasks.register<TestProgramsTask>("testOlderPrograms$suffix") {
        sources.from(fileTree("src/test/older"))
        kotlinNativeHome.set(kotlinNative)
        target.set(platform.klibName)
        libraryName.set("older")
        olderFormat.set("2.3")
        outputDirectory.set(layout.buildDirectory.dir("older-programs/${platform.directory}"))
    }

    for (edit in listOf("original", "body", "text", "addition")) {
        val name = edit.replaceFirstChar(Char::uppercase)
        val root = layout.buildDirectory.dir("edit-sources/${platform.directory}/$edit")
        val editedSources = tasks.register<Sync>("testEditSources$suffix$name") {
            val changes = layout.projectDirectory.dir("src/test/edits/$edit")
            val replaced = changes.asFile.list().orEmpty().toSet()
            from(changes)
            if (edit != "original") from("src/test/edits/original") { exclude { it.name in replaced } }
            into(root)
        }
        val library = tasks.register<TestProgramsTask>("testEdits$suffix$name") {
            sources.from(editedSources.map { it.outputs.files.asFileTree })
            sourceRoot.set(root)
            kotlinNativeHome.set(kotlinNative)
            target.set(platform.klibName)
            outputDirectory.set(layout.buildDirectory.dir("edits/${platform.directory}/$edit"))
        }
        testEdits.configure { into("${platform.klibName}/$edit") { from(library) } }
    }

    testInterop.configure { into(platform.klibName) { from(interopKlibs) } }
    testPrograms.configure { into(platform.klibName) { from(programs, olderPrograms) } }
}

fun toolProperties(): CommandLineArgumentProvider {
    val driverDirectory = driverPath.map { it.singleFile }
    val runtimeDirectory = runtimePath.map { it.singleFile }
    val dependencies = toolchain.dependencies
    return CommandLineArgumentProvider {
        listOf(
            "-Dsora.native.dir=${driverDirectory.get()}",
            "-Dsora.runtime.dir=${runtimeDirectory.get()}",
            "-Dsora.dependencies=${dependencies.get()}",
        )
    }
}

tasks.processResources {
    val version = project.version.toString()
    inputs.property("version", version)
    filesMatching("sora.properties") { expand("version" to version) }
}

application {
    mainClass = "gg.sona.sora.compiler.Main"
    applicationDefaultJvmArgs = listOf("--enable-native-access=ALL-UNNAMED")
}

tasks.named<JavaExec>("run") {
    inputs.files(driverPath, runtimePath)
    jvmArgumentProviders.add(toolProperties())
}

tasks.test {
    val programs = layout.buildDirectory.dir("test-programs")
    val interop = layout.buildDirectory.dir("test-interop")
    val standardLibrary = kotlinNative.map { "$it/klib/common/stdlib" }
    val platform = kotlinNative.map { "$it/klib/platform" }
    inputs.files(driverPath, runtimePath, testPrograms, testInterop, testEdits)
    val edits = layout.buildDirectory.dir("test-edits")
    maxHeapSize = "2g"
    systemProperty("junit.jupiter.execution.parallel.enabled", true)
    systemProperty("junit.jupiter.execution.parallel.mode.classes.default", "concurrent")
    providers.gradleProperty("sora.test.shard").orNull?.let { systemProperty("sora.test.shard", it) }
    jvmArgumentProviders.add(toolProperties())
    jvmArgumentProviders.add {
        listOf(
            "-Dsora.test.programs=${programs.get().asFile}",
            "-Dsora.test.edits=${edits.get().asFile}",
            "-Dsora.test.interop=${interop.get().asFile}",
            "-Dsora.test.stdlib=${standardLibrary.get()}",
            "-Dsora.test.platform=${platform.get()}",
        )
    }
}
