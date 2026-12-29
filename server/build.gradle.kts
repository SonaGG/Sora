import gg.sona.sora.gradle.DistributionTask
import gg.sona.sora.gradle.SoraToolchain

plugins {
    id("sora.kotlin")
}

val driver = configurations.dependencyScope("driver")
val driverPath = configurations.resolvable("driverPath") { extendsFrom(driver.get()) }
val runtime = configurations.dependencyScope("runtime")
val runtimePath = configurations.resolvable("runtimePath") { extendsFrom(runtime.get()) }
val client = configurations.dependencyScope("client")
val clientPath = configurations.resolvable("clientPath") { extendsFrom(client.get()) }

dependencies {
    implementation(project(":compiler"))
    implementation(project(":client"))
    driver(project(":native:llvm", "nativeLibrary"))
    runtime(project(":native:runtime", "nativeLibrary"))
    client(project(":client"))
}

val toolchain = SoraToolchain(providers)

tasks.register<DistributionTask>("distribution") {
    group = "build"
    description = "Builds a Kotlin/Native home whose compiler is Sora"
    stock = toolchain.kotlinNative
    dependencies = toolchain.dependencies
    javaHome = javaToolchains.launcherFor(java.toolchain).map { it.metadata.installationPath.asFile.path }
    clientJars.from(clientPath)
    serverJars.from(tasks.jar, configurations.runtimeClasspath)
    driverDirectory.from(driverPath)
    runtimeDirectory.from(runtimePath)
    outputDirectory = layout.buildDirectory.dir("distributions")
}
