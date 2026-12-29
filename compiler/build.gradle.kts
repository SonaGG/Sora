import gg.sona.sora.gradle.RuntimePlatform
import gg.sona.sora.gradle.TestInteropTask
import gg.sona.sora.gradle.TestProgramsTask

plugins {
    id("sora.kotlin")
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
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
}

val konan = providers.systemProperty("user.home").map { "$it/.konan" }
val kotlinNative = konan.map { "$it/kotlin-native-prebuilt-windows-x86_64-2.4.21" }

val testInterop = tasks.register<Sync>("testInterop") { into(layout.buildDirectory.dir("test-interop")) }
val testPrograms = tasks.register<Sync>("testPrograms") { into(layout.buildDirectory.dir("test-programs")) }
val testEdits = tasks.register<Sync>("testEdits") { into(layout.buildDirectory.dir("test-edits")) }

for (platform in RuntimePlatform.entries) {
    val suffix = platform.taskSuffix

    val interop = tasks.register<TestInteropTask>("testInterop$suffix") {
        sources.set(layout.projectDirectory.dir("src/test/interop"))
        kotlinNativeHome.set(kotlinNative)
        dependencies.set(konan.map { "$it/dependencies" })
        this.platform.set(platform)
        outputDirectory.set(layout.buildDirectory.dir("interop/${platform.directory}"))
    }

    val programs = tasks.register<TestProgramsTask>("testPrograms$suffix") {
        sources.from(fileTree("src/test/programs") { exclude(if (platform.isLinux) "windows/**" else "linux/**") })
        libraries.from(interop.map { it.outputs.files.asFileTree.matching { include("*.klib") } })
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

    testInterop.configure { into(platform.klibName) { from(interop) } }
    testPrograms.configure { into(platform.klibName) { from(programs, olderPrograms) } }
}

fun toolProperties(): CommandLineArgumentProvider {
    val driverDirectory = driverPath.map { it.singleFile }
    val runtimeDirectory = runtimePath.map { it.singleFile }
    val dependencies = konan.map { "$it/dependencies" }
    return CommandLineArgumentProvider {
        listOf(
            "-Dsora.native.dir=${driverDirectory.get()}",
            "-Dsora.runtime.dir=${runtimeDirectory.get()}",
            "-Dsora.dependencies=${dependencies.get()}",
        )
    }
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
