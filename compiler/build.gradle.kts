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
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
}

val konan = providers.systemProperty("user.home").map { "$it/.konan" }
val kotlinNative = konan.map { "$it/kotlin-native-prebuilt-windows-x86_64-2.4.21" }

val testInterop = tasks.register<TestInteropTask>("testInterop") {
    sources.set(layout.projectDirectory.dir("src/test/interop"))
    kotlinNativeHome.set(kotlinNative)
    dependencies.set(konan.map { "$it/dependencies" })
    outputDirectory.set(layout.buildDirectory.dir("test-interop"))
}

val testPrograms = tasks.register<TestProgramsTask>("testPrograms") {
    sources.from(fileTree("src/test/programs"))
    libraries.from(testInterop.map { it.outputs.files.asFileTree.matching { include("*.klib") } })
    kotlinNativeHome.set(kotlinNative)
    outputDirectory.set(layout.buildDirectory.dir("test-programs"))
}

fun toolProperties(): CommandLineArgumentProvider {
    val driverDirectory = driverPath.map { it.singleFile }
    val runtimeDirectory = runtimePath.map { it.singleFile }
    val sysroot = konan.map { "$it/dependencies/msys2-mingw-w64-x86_64-2" }
    return CommandLineArgumentProvider {
        listOf(
            "-Dsora.native.dir=${driverDirectory.get()}",
            "-Dsora.runtime.dir=${runtimeDirectory.get()}",
            "-Dsora.sysroot=${sysroot.get()}",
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
    val programs = testPrograms.flatMap { it.outputDirectory }
    val interop = testInterop.flatMap { it.outputDirectory }
    val standardLibrary = kotlinNative.map { "$it/klib/common/stdlib" }
    val platform = kotlinNative.map { "$it/klib/platform/mingw_x64" }
    inputs.files(driverPath, runtimePath, programs, interop)
    jvmArgumentProviders.add(toolProperties())
    jvmArgumentProviders.add {
        listOf(
            "-Dsora.test.programs=${programs.get().asFile}/programs.klib",
            "-Dsora.test.interop=${interop.get().asFile}/shapes.klib",
            "-Dsora.test.stdlib=${standardLibrary.get()}",
            "-Dsora.test.platform=${platform.get()}",
        )
    }
}
